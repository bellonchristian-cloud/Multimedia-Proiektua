package eus.christian.myapplication.feature.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.ExerciseTranslationEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.engine.StrengthEvolutionEngine
import eus.christian.myapplication.domain.engine.StrengthEvolutionInput
import eus.christian.myapplication.domain.engine.StrengthEvolutionPoint
import eus.christian.myapplication.domain.model.ExerciseRole
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class ExerciseMusclePartUi(
    val muscleId: String,
    val role: ExerciseRole,
    val stimulus: Double,
    val relativePercent: Int,
)

data class ExerciseMuscleGroupUi(
    val groupId: String,
    val role: ExerciseRole,
    val parts: List<ExerciseMusclePartUi>,
)

data class ExerciseDetailUiState(
    val loading: Boolean = true,
    val exercise: ExerciseEntity? = null,
    val translations: Map<String, ExerciseTranslationEntity> = emptyMap(),
    val muscles: List<ExerciseMuscleEntity> = emptyList(),
    val muscleParts: List<ExerciseMusclePartUi> = emptyList(),
    val muscleGroups: List<ExerciseMuscleGroupUi> = emptyList(),
    val categoryLabels: Map<String, String> = emptyMap(),
    val equipmentLabels: Map<String, String> = emptyMap(),
    val muscleLabels: Map<String, Map<String, String>> = emptyMap(),
    val targetLabels: Map<String, String> = emptyMap(),
    val defaultRestSec: Int = 120,
    val restOverrideSec: Int? = null,
    val defaultTargetRir: Int = 2,
    val rirOverride: Int? = null,
    val strengthEvolution: List<StrengthEvolutionPoint> = emptyList(),
)

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    private val exerciseDao: ExerciseDao,
    private val workoutDao: WorkoutDao,
    private val profileDao: ProfileDao,
    private val taxonomy: Taxonomy,
    private val preferences: AppPreferences,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val exerciseId: String = savedStateHandle.get<String>("exerciseId").orEmpty()
    private val _state = MutableStateFlow(ExerciseDetailUiState())
    val state: StateFlow<ExerciseDetailUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                preferences.defaultRestSec,
                preferences.exerciseRestOverrides,
                preferences.defaultTargetRir,
                preferences.exerciseRirOverrides,
            ) { baseRest, restOverrides, baseRir, rirOverrides ->
                ExerciseDetailPreferences(
                    defaultRestSec = baseRest,
                    restOverrideSec = restOverrides[exerciseId],
                    defaultTargetRir = baseRir,
                    rirOverride = rirOverrides[exerciseId],
                )
            }.collect { prefs ->
                _state.value = _state.value.copy(
                    defaultRestSec = prefs.defaultRestSec,
                    restOverrideSec = prefs.restOverrideSec,
                    defaultTargetRir = prefs.defaultTargetRir,
                    rirOverride = prefs.rirOverride,
                )
            }
        }
        viewModelScope.launch {
            coroutineScope {
                val exerciseDeferred = async { exerciseDao.getById(exerciseId) }
                val translationsDeferred = async { exerciseDao.getTranslations(exerciseId) }
                val musclesDeferred = async { exerciseDao.getMuscles(exerciseId) }
                val bodyWeightDeferred = async {
                    runCatching { profileDao.getLatestWeight()?.weightKg }.getOrNull()
                }
                val evolutionRowsDeferred = async {
                    workoutDao.getStrengthEvolutionRows(exerciseId)
                }
                val exercise = exerciseDeferred.await()
                if (exercise == null) {
                    _state.value = ExerciseDetailUiState(loading = false)
                    return@coroutineScope
                }
                val translations = translationsDeferred.await().associateBy { it.lang }
                val muscles = musclesDeferred.await()
                val activationContext = ExerciseActivationContext(
                    nameOriginal = exercise.nameOriginal,
                    target = exercise.target,
                    muscleGroup = exercise.muscleGroup,
                    equipment = exercise.equipment,
                    category = exercise.category,
                    bodyPart = exercise.bodyPart,
                )
                val activationParts = if (exercise.isStretch) {
                    emptyList()
                } else {
                    MuscleActivationEngine.displayParts(activationContext, muscles)
                }
                val maxStimulus = activationParts.maxOfOrNull { it.stimulus }?.takeIf { it > 0.0 } ?: 1.0
                val partUis = activationParts.map { part ->
                    ExerciseMusclePartUi(
                        muscleId = part.muscleId,
                        role = part.role,
                        stimulus = part.stimulus,
                        relativePercent = ((part.stimulus / maxStimulus) * 100.0)
                            .roundToInt()
                            .coerceIn(1, 100),
                    )
                }
                fun roleRank(role: ExerciseRole): Int = when (role) {
                    ExerciseRole.PRIMARY -> 3
                    ExerciseRole.SECONDARY -> 2
                    ExerciseRole.STABILIZER -> 1
                }
                val muscleGroups = activationParts.zip(partUis)
                    .groupBy { (activation, _) -> activation.coarseMuscleId }
                    .map { (groupId, items) ->
                        val parts = items.map { it.second }.sortedWith(
                            compareByDescending<ExerciseMusclePartUi> { roleRank(it.role) }
                                .thenByDescending { it.stimulus },
                        )
                        ExerciseMuscleGroupUi(
                            groupId = groupId,
                            role = parts.first().role,
                            parts = parts,
                        )
                    }
                    .sortedWith(
                        compareByDescending<ExerciseMuscleGroupUi> { roleRank(it.role) }
                            .thenByDescending { group -> group.parts.maxOfOrNull { it.stimulus } ?: 0.0 },
                    )
                val langs = listOf("es", "eu", "en")
                val labelIds = (
                    muscles.map { it.muscleId } +
                        activationParts.map { it.muscleId } +
                        muscleGroups.map { it.groupId }
                    ).distinct()
                val muscleLabels = langs.associateWith { lang ->
                    labelIds.associateWith { id -> taxonomy.muscleLabel(id, lang) }
                }
                val bodyWeightKg = bodyWeightDeferred.await()
                val evolutionRows = evolutionRowsDeferred.await()
                val strengthEvolution = if (exercise.isStretch) emptyList() else StrengthEvolutionEngine.points(
                    rows = evolutionRows.map { row ->
                        StrengthEvolutionInput(
                            sessionId = row.sessionId,
                            localDate = row.localDate,
                            weightKg = row.weightKg,
                            reps = row.reps,
                            repsRight = row.repsRight,
                            rir = row.rir,
                            isPerSide = row.isPerSide,
                            equipment = row.equipment,
                        )
                    },
                    bodyWeightKg = bodyWeightKg,
                )
                val primaryIds = muscles.filter { it.role == ExerciseRole.PRIMARY }.map { it.muscleId }
                val targetLabels = langs.associateWith { lang ->
                    if (primaryIds.isNotEmpty()) {
                        primaryIds.joinToString(", ") { muscleLabels[lang]?.get(it) ?: it }
                    } else {
                        taxonomy.targetLabel(exercise.target, lang)
                    }
                }
                _state.value = _state.value.copy(
                    loading = false,
                    exercise = exercise,
                    translations = translations,
                    muscles = muscles,
                    muscleParts = partUis,
                    muscleGroups = muscleGroups,
                    categoryLabels = langs.associateWith { taxonomy.categoryLabel(exercise.category, it) },
                    equipmentLabels = langs.associateWith { taxonomy.equipmentLabel(exercise.equipment, it) },
                    muscleLabels = muscleLabels,
                    targetLabels = targetLabels,
                    strengthEvolution = strengthEvolution,
                )
            }
        }
    }

    fun setExerciseRest(seconds: Int) {
        viewModelScope.launch {
            preferences.setExerciseRestOverride(exerciseId, seconds)
        }
    }

    fun setExerciseRir(rir: Int) {
        viewModelScope.launch {
            preferences.setExerciseRirOverride(exerciseId, rir)
        }
    }
}

private data class ExerciseDetailPreferences(
    val defaultRestSec: Int,
    val restOverrideSec: Int?,
    val defaultTargetRir: Int,
    val rirOverride: Int?,
)
