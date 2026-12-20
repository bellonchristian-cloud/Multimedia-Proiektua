package eus.christian.myapplication.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ExerciseDisplayRow
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.model.ExerciseRole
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
    val emphasizedMuscleIds: Set<String> = emptySet(),
)

data class LibraryUiState(
    val loading: Boolean = true,
    val lang: String = "es",
    val query: String = "",
    val cardioOnly: Boolean = false,
    val muscleGroupFilter: String? = null,
    val equipmentFilter: String? = null,
    val muscleEmphasisFilter: String? = null,
    val muscleGroups: List<String> = emptyList(),
    val strengthEquipments: List<String> = emptyList(),
    val cardioEquipments: List<String> = emptyList(),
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
        get() = if (cardioOnly) cardioEquipments else strengthEquipments

    val visibleMuscleEmphasisOptions: List<String>
        get() = if (cardioOnly) {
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
        // El catálogo empaquetado es estático durante el proceso; evita reconstruir 1.324 filas al reabrir la biblioteca.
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
                                ExerciseRowUi(
                                    row = row,
                                    categoryLabel = taxonomy.categoryLabel(row.exercise.category, lang),
                                    equipmentLabel = taxonomy.equipmentLabel(row.exercise.equipment, lang),
                                    targetLabel = primaryMuscleId?.let { taxonomy.muscleLabel(it, lang) }
                                        ?: taxonomy.targetLabel(row.exercise.target, lang),
                                    searchText = searchText,
                                    normalizedSearchText = TextNormalizer.normalize(searchText),
                                    muscleGroupIds = muscles.mapNotNull { muscleSectionByMuscle[it.muscleId] }.toSet(),
                                    emphasizedMuscleIds = if (row.exercise.isCardio) {
                                        emptySet()
                                    } else {
                                        emphasizedMuscleIds(row.exercise, muscles)
                                    },
                                )
                            }
                        }
                    }.awaitAll().flatten()
                }
                allRows = rows
                val muscleGroups = muscleListSections.map { it.id }
                val groupOrder = muscleGroups.withIndex().associate { it.value to it.index }
                val strengthRows = rows.filterNot { it.row.exercise.isCardio }
                val emphasisOptions = strengthRows.flatMap { it.emphasizedMuscleIds }.distinct()
                    .sortedWith(
                        compareBy(
                            { groupOrder[muscleSectionByMuscle[it]] ?: Int.MAX_VALUE },
                            { taxonomy.muscleLabel(it, normalizedLang) },
                        ),
                    )
                val strengthEquipments = strengthRows.map { it.row.exercise.equipment }.distinct().sorted()
                val cardioEquipments = rows.filter { it.row.exercise.isCardio }
                    .map { it.row.exercise.equipment }.distinct().sorted()
                val equipments = (strengthEquipments + cardioEquipments).distinct().sorted()
                val emphasisByGroup = muscleGroups.associateWith { groupId ->
                    strengthRows
                        .flatMap { it.emphasizedMuscleIds }
                        .filter { muscleSectionByMuscle[it] == groupId }
                        .distinct()
                        .sortedBy { taxonomy.muscleLabel(it, normalizedLang) }
                }
                val loadedState = _state.value.copy(
                    loading = false,
                    totalCount = data.size,
                    muscleGroups = muscleGroups,
                    strengthEquipments = strengthEquipments,
                    cardioEquipments = cardioEquipments,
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

    private fun emphasizedMuscleIds(
        exercise: ExerciseEntity,
        muscles: List<ExerciseMuscleEntity>,
    ): Set<String> {
        if (muscles.isEmpty()) return emptySet()
        val activationParts = MuscleActivationEngine.parts(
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
        val primary = activationParts.filter { it.role == ExerciseRole.PRIMARY }
        if (primary.isEmpty()) return emptySet()
        return primary.groupBy { it.coarseMuscleId }.flatMap { (_, group) ->
            val maxStimulus = group.maxOf { it.stimulus }
            group.filter { it.stimulus >= maxStimulus - 1e-9 }.map { it.muscleId }
        }.toSet()
    }

    fun setQuery(query: String) {
        _state.value = _state.value.copy(query = query)
        applyFilters()
    }

    fun setCardioOnly(cardioOnly: Boolean) {
        val current = _state.value
        if (current.cardioOnly == cardioOnly) return
        val targetEquipments = if (cardioOnly) current.cardioEquipments else current.strengthEquipments
        val compatibleEquipment = current.equipmentFilter?.takeIf { it in targetEquipments }
        _state.value = if (cardioOnly) {
            current.copy(
                cardioOnly = true,
                muscleGroupFilter = null,
                muscleEmphasisFilter = null,
                equipmentFilter = compatibleEquipment,
            )
        } else {
            current.copy(
                cardioOnly = false,
                equipmentFilter = compatibleEquipment,
            )
        }
        applyFilters()
    }

    fun setMuscleGroupFilter(groupId: String?) {
        val current = _state.value
        if (current.cardioOnly) return
        val visibleEmphasis = if (groupId == null) {
            current.muscleEmphasisOptions
        } else {
            current.muscleEmphasisByGroup[groupId].orEmpty()
        }
        val compatibleEmphasis = current.muscleEmphasisFilter?.takeIf { it in visibleEmphasis }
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
        if (_state.value.cardioOnly) return
        _state.value = _state.value.copy(muscleEmphasisFilter = muscleId)
        applyFilters()
    }

    private fun applyFilters() {
        val current = _state.value
        val cardioOnly = current.cardioOnly
        val groupFilter = current.muscleGroupFilter
        val equipmentFilter = current.equipmentFilter
        val emphasisFilter = current.muscleEmphasisFilter
        val query = TextNormalizer.normalize(current.query)
        val terms = if (query.isBlank()) emptyList() else query.split(' ').filter { it.isNotEmpty() }
        val hasFilters = groupFilter != null || equipmentFilter != null || emphasisFilter != null
        val filtered = if (terms.isEmpty() && !hasFilters) {
            if (cardioOnly) allRows.filter { it.row.exercise.isCardio } else allRows.filterNot { it.row.exercise.isCardio }
        } else {
            allRows.filter { row ->
                val exercise = row.row.exercise
                exercise.isCardio == cardioOnly &&
                    (equipmentFilter == null || exercise.equipment == equipmentFilter) &&
                    (cardioOnly || groupFilter == null || groupFilter in row.muscleGroupIds) &&
                    (cardioOnly || emphasisFilter == null || emphasisFilter in row.emphasizedMuscleIds) &&
                    terms.all { term -> row.normalizedSearchText.contains(term) }
            }
        }
        _state.value = current.copy(rows = filtered, loading = false, error = null)
    }
}
