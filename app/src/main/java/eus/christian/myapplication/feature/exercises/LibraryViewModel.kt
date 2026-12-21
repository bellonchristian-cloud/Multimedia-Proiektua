package eus.christian.myapplication.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ExerciseDisplayRow
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.exerciseType
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.ExerciseType
import eus.christian.myapplication.feature.recovery.muscleListSections
import eus.christian.myapplication.feature.recovery.muscleSectionByMuscle
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ExerciseRowUi(
    val row: ExerciseDisplayRow,
    val categoryLabel: String,
    val equipmentLabel: String,
    val targetLabel: String = "",
    val searchText: String = "",
    val normalizedSearchText: String = "",
    val muscleGroupIds: Set<String> = emptySet(),
    val primaryMuscleStimuli: Map<String, Double> = emptyMap(),
    val allMuscleStimuli: Map<String, Double> = emptyMap(),
    val muscleRoles: Map<String, ExerciseRole> = emptyMap(),
    val maxMuscleStimulus: Double = 1.0,
)

data class LibraryUiState(
    val loading: Boolean = true,
    val lang: String = "es",
    val query: String = "",
    val exerciseType: ExerciseType = ExerciseType.STRENGTH,
    val muscleGroupFilter: String? = null,
    val equipmentFilter: String? = null,
    val muscleEmphasisFilter: String? = null,
    val muscleGroups: List<String> = emptyList(),
    val strengthEquipments: List<String> = emptyList(),
    val isometricEquipments: List<String> = emptyList(),
    val cardioEquipments: List<String> = emptyList(),
    val stretchEquipments: List<String> = emptyList(),
    val muscleEmphasisOptions: List<String> = emptyList(),
    val muscleEmphasisByGroup: Map<String, List<String>> = emptyMap(),
    val muscleGroupLabels: Map<String, String> = emptyMap(),
    val equipmentLabels: Map<String, String> = emptyMap(),
    val muscleEmphasisLabels: Map<String, String> = emptyMap(),
    val totalCount: Int = 0,
    val rows: List<ExerciseRowUi> = emptyList(),
    val error: String? = null,
) {
    val visibleEquipments: List<String>
        get() = when (exerciseType) {
            ExerciseType.STRENGTH -> strengthEquipments
            ExerciseType.ISOMETRIC -> isometricEquipments
            ExerciseType.CARDIO -> cardioEquipments
            ExerciseType.STRETCH -> stretchEquipments
        }

    val visibleMuscleEmphasisOptions: List<String>
        get() = if (exerciseType != ExerciseType.STRENGTH) {
            emptyList()
        } else {
            muscleGroupFilter?.let { muscleEmphasisByGroup[it].orEmpty() } ?: muscleEmphasisOptions
        }
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val exerciseDao: ExerciseDao,
    private val taxonomy: Taxonomy,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()
    private var allRows: List<ExerciseRowUi> = emptyList()
    private var loadJob: Job? = null

    companion object {
        // El catálogo empaquetado es estático durante el proceso; evita reconstruir 1.654 filas al reabrir la biblioteca.
        private val libraryCache = ConcurrentHashMap<String, LibraryUiState>()
    }

    fun load(lang: String, query: String) {
        val normalizedLang = when (lang) {
            "eu" -> "eu"
            "en" -> "en"
            else -> "es"
        }
        val current = _state.value
        if (current.lang == normalizedLang && allRows.isNotEmpty() && current.totalCount > 0) {
            _state.value = current.copy(query = query)
            applyFilters()
            return
        }
        val cached = libraryCache[normalizedLang]
        if (cached != null) {
            allRows = cached.rows
            _state.value = cached.copy(query = query)
            applyFilters()
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.value = LibraryUiState(loading = true, lang = normalizedLang, query = query)
            runCatching {
                coroutineScope {
                    val pageDeferred = async {
                        exerciseDao.getLibraryPage(lang = normalizedLang, limit = 2000, offset = 0)
                    }
                    val musclesDeferred = async { exerciseDao.getAllMuscles() }
                    pageDeferred.await() to musclesDeferred.await()
                }
            }.onSuccess { (data, allMuscles) ->
                val musclesByExercise = allMuscles.groupBy { it.exerciseId }
                val rows = withContext(Dispatchers.Default) {
                    val lang = _state.value.lang
                    data.chunked(256).map { chunk ->
                        async {
                            chunk.map { row ->
                                val display = ExerciseNameFormatter.withoutVariant(row.displayName ?: row.exercise.nameOriginal)
                                val searchText = display + " " +
                                    ExerciseNameFormatter.withoutVariant(row.exercise.nameOriginal)
                                val muscles = musclesByExercise[row.exercise.id].orEmpty()
                                val primaryMuscleId = muscles
                                    .filter { it.role == ExerciseRole.PRIMARY }
                                    .minByOrNull { it.muscleId }?.muscleId
                                val stimulusData = if (row.exercise.exerciseType != ExerciseType.STRENGTH) {
                                    null
                                } else {
                                    exerciseStimulusData(row.exercise, muscles)
                                }
                                ExerciseRowUi(
                                    row = row,
                                    categoryLabel = taxonomy.categoryLabel(row.exercise.category, lang),
                                    equipmentLabel = taxonomy.equipmentLabel(row.exercise.equipment, lang),
                                    targetLabel = primaryMuscleId?.let { taxonomy.muscleLabel(it, lang) }
                                        ?: taxonomy.targetLabel(row.exercise.target, lang),
                                    searchText = searchText,
                                    normalizedSearchText = TextNormalizer.normalize(searchText),
                                    muscleGroupIds = muscles.mapNotNull { muscleSectionByMuscle[it.muscleId] }.toSet(),
                                    primaryMuscleStimuli = stimulusData?.primaryStimuli.orEmpty(),
                                    allMuscleStimuli = stimulusData?.allStimuli.orEmpty(),
                                    muscleRoles = stimulusData?.roles.orEmpty(),
                                    maxMuscleStimulus = stimulusData?.maxStimulus ?: 1.0,
                                )
                            }
                        }
                    }.awaitAll().flatten()
                }
                allRows = rows
                val muscleGroups = muscleListSections.map { it.id }
                val emphasisByGroup = muscleListSections.associate { section ->
                    section.id to (if (section.partIds.isNotEmpty()) section.partIds else listOf(section.id))
                }
                val emphasisOptions = muscleListSections.flatMap { section ->
                    if (section.partIds.isNotEmpty()) section.partIds else listOf(section.id)
                }
                val strengthEquipments = rows
                    .filter { it.row.exercise.exerciseType == ExerciseType.STRENGTH }
                    .map { it.row.exercise.equipment }.distinct().sorted()
                val isometricEquipments = rows
                    .filter { it.row.exercise.exerciseType == ExerciseType.ISOMETRIC }
                    .map { it.row.exercise.equipment }.distinct().sorted()
                val cardioEquipments = rows
                    .filter { it.row.exercise.exerciseType == ExerciseType.CARDIO }
                    .map { it.row.exercise.equipment }.distinct().sorted()
                val stretchEquipments = rows
                    .filter { it.row.exercise.exerciseType == ExerciseType.STRETCH }
                    .map { it.row.exercise.equipment }.distinct().sorted()
                val equipments = (strengthEquipments + isometricEquipments + cardioEquipments + stretchEquipments).distinct().sorted()
                val loadedState = _state.value.copy(
                    loading = false,
                    totalCount = data.size,
                    muscleGroups = muscleGroups,
                    strengthEquipments = strengthEquipments,
                    isometricEquipments = isometricEquipments,
                    cardioEquipments = cardioEquipments,
                    stretchEquipments = stretchEquipments,
                    muscleEmphasisOptions = emphasisOptions,
                    muscleEmphasisByGroup = emphasisByGroup,
                    muscleGroupLabels = muscleGroups.associateWith {
                        taxonomy.muscleLabel(it, _state.value.lang)
                    },
                    equipmentLabels = equipments.associateWith {
                        taxonomy.equipmentLabel(it, _state.value.lang)
                    },
                    muscleEmphasisLabels = emphasisOptions.associateWith {
                        taxonomy.muscleLabel(it, normalizedLang)
                    },
                    error = null,
                    rows = rows,
                )
                _state.value = loadedState
                applyFilters()
                libraryCache[normalizedLang] = loadedState.copy(query = "")
            }.onFailure { error ->
                _state.value = _state.value.copy(
                    loading = false,
                    rows = emptyList(),
                    error = error.message ?: "Error",
                )
            }
        }
    }

    fun setQuery(query: String) {
        _state.value = _state.value.copy(query = query)
        applyFilters()
    }

    fun setExerciseType(type: ExerciseType) {
        val current = _state.value
        if (current.exerciseType == type) return
        val targetEquipments = when (type) {
            ExerciseType.STRENGTH -> current.strengthEquipments
            ExerciseType.ISOMETRIC -> current.isometricEquipments
            ExerciseType.CARDIO -> current.cardioEquipments
            ExerciseType.STRETCH -> current.stretchEquipments
        }
        val compatibleEquipment = current.equipmentFilter?.takeIf { it in targetEquipments }
        val compatibleGroup = if (type == ExerciseType.CARDIO) null else current.muscleGroupFilter
        val compatibleEmphasis = if (type == ExerciseType.STRENGTH) current.muscleEmphasisFilter else null
        _state.value = current.copy(
            exerciseType = type,
            muscleGroupFilter = compatibleGroup,
            muscleEmphasisFilter = compatibleEmphasis,
            equipmentFilter = compatibleEquipment,
        )
        applyFilters()
    }

    fun setMuscleGroupFilter(groupId: String?) {
        val current = _state.value
        if (current.exerciseType == ExerciseType.CARDIO) return
        val visibleEmphasis = if (groupId == null) {
            current.muscleEmphasisOptions
        } else {
            current.muscleEmphasisByGroup[groupId].orEmpty()
        }
        val compatibleEmphasis = if (current.exerciseType == ExerciseType.STRENGTH) {
            current.muscleEmphasisFilter?.takeIf { it in visibleEmphasis }
        } else {
            null
        }
        _state.value = current.copy(
            muscleGroupFilter = groupId,
            muscleEmphasisFilter = compatibleEmphasis,
        )
        applyFilters()
    }

    fun setEquipmentFilter(equipment: String?) {
        _state.value = _state.value.copy(equipmentFilter = equipment)
        applyFilters()
    }

    fun setMuscleEmphasisFilter(muscleId: String?) {
        if (_state.value.exerciseType != ExerciseType.STRENGTH) return
        _state.value = _state.value.copy(muscleEmphasisFilter = muscleId)
        applyFilters()
    }

    private fun applyFilters() {
        val current = _state.value
        val type = current.exerciseType
        val groupFilter = current.muscleGroupFilter
        val equipmentFilter = current.equipmentFilter
        val emphasisFilter = current.muscleEmphasisFilter
        val query = TextNormalizer.normalize(current.query)
        val terms = if (query.isBlank()) emptyList() else query.split(' ').filter { it.isNotEmpty() }
        val emphasisId = emphasisFilter?.takeIf { type == ExerciseType.STRENGTH }
        val filtered = filterLibraryRows(
            rows = allRows,
            type = type,
            groupFilter = groupFilter,
            equipmentFilter = equipmentFilter,
            emphasisFilter = emphasisId,
            terms = terms,
        )
        _state.value = current.copy(rows = filtered, loading = false, error = null)
    }
}

internal data class ExerciseStimulusData(
    val primaryStimuli: Map<String, Double>,
    val allStimuli: Map<String, Double>,
    val roles: Map<String, ExerciseRole>,
    val maxStimulus: Double,
)

/**
 * Estímulos por parte del ejercicio (PRIMARY y resto de roles) y estímulo máximo,
 * con el mismo cálculo que la ficha para que el porcentaje relativo coincida.
 */
internal fun exerciseStimulusData(
    exercise: ExerciseEntity,
    muscles: List<ExerciseMuscleEntity>,
): ExerciseStimulusData {
    if (muscles.isEmpty()) {
        return ExerciseStimulusData(emptyMap(), emptyMap(), emptyMap(), 1.0)
    }
    val activationParts = MuscleActivationEngine.displayParts(
        ExerciseActivationContext(
            nameOriginal = exercise.nameOriginal,
            target = exercise.target,
            muscleGroup = exercise.muscleGroup,
            equipment = exercise.equipment,
            category = exercise.category,
            bodyPart = exercise.bodyPart,
        ),
        muscles,
    )
    val primary = LinkedHashMap<String, Double>()
    val all = LinkedHashMap<String, Double>()
    val roles = LinkedHashMap<String, ExerciseRole>()
    activationParts.forEach { part ->
        all[part.muscleId] = (all[part.muscleId] ?: 0.0) + part.stimulus
        roles[part.muscleId] = part.role
        if (part.role == ExerciseRole.PRIMARY) {
            primary[part.muscleId] = (primary[part.muscleId] ?: 0.0) + part.stimulus
        }
    }
    val maxStimulus = activationParts.maxOfOrNull { it.stimulus }?.takeIf { it > 0.0 } ?: 1.0
    return ExerciseStimulusData(
        primaryStimuli = primary,
        allStimuli = all,
        roles = roles,
        maxStimulus = maxStimulus,
    )
}

/**
 * Partes que el ejercicio trabaja como PRIMARY, cada una con su estímulo efectivo,
 * y estímulo máximo del ejercicio (mismo cálculo que la ficha para que el porcentaje
 * relativo coincida en ambos sitios).
 * No se limita a la parte dominante del grupo: así el filtro de énfasis encuentra
 * todos los ejercicios donde el músculo es principal y puede ordenarlos por estímulo.
 */
internal fun exerciseStimulusBreakdown(
    exercise: ExerciseEntity,
    muscles: List<ExerciseMuscleEntity>,
): Pair<Map<String, Double>, Double> {
    val data = exerciseStimulusData(exercise, muscles)
    return data.primaryStimuli to data.maxStimulus
}

internal fun primaryMuscleStimuli(
    exercise: ExerciseEntity,
    muscles: List<ExerciseMuscleEntity>,
): Map<String, Double> = exerciseStimulusData(exercise, muscles).primaryStimuli

internal fun filterLibraryRows(
    rows: List<ExerciseRowUi>,
    type: ExerciseType,
    groupFilter: String?,
    equipmentFilter: String?,
    emphasisFilter: String?,
    terms: List<String>,
): List<ExerciseRowUi> {
    val groupAllowed = type != ExerciseType.CARDIO
    val emphasisAllowed = type == ExerciseType.STRENGTH
    val emphasisId = emphasisFilter?.takeIf { emphasisAllowed }
    val filtered = rows.filter { row ->
        val exercise = row.row.exercise
        exercise.exerciseType == type &&
            (equipmentFilter == null || exercise.equipment == equipmentFilter) &&
            (!groupAllowed || groupFilter == null || groupFilter in row.muscleGroupIds) &&
            terms.all { term -> row.normalizedSearchText.contains(term) }
    }
    if (emphasisId == null) return filtered
    val primaryMatches = filtered.filter { (it.primaryMuscleStimuli[emphasisId] ?: 0.0) > 0.0 }
    if (primaryMatches.isNotEmpty()) {
        return primaryMatches.sortedWith(
            compareByDescending<ExerciseRowUi> { it.primaryMuscleStimuli[emphasisId] ?: 0.0 },
        )
    }
    // Si no hay ejercicios donde el músculo sea PRIMARY, se muestran todos los que lo
    // contienen como SECONDARY o STABILIZER, ordenados por su estímulo descendente.
    return filtered
        .filter { (it.allMuscleStimuli[emphasisId] ?: 0.0) > 0.0 }
        .sortedWith(
            compareByDescending<ExerciseRowUi> { it.allMuscleStimuli[emphasisId] ?: 0.0 },
        )
}
