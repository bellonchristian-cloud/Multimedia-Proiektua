package eus.christian.myapplication.feature.plans

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.ExerciseDisplayRow
import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.domain.engine.BodyWeightLoad
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.repository.PlanRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlanExerciseUi(
    val exercise: PlanExerciseEntity,
    val name: String,
    val sets: List<PlanSetEntity>,
    val isBodyWeight: Boolean = false,
)

data class SessionEditorUiState(
    val loading: Boolean = true,
    val session: PlanSessionEntity? = null,
    val exercises: List<PlanExerciseUi> = emptyList(),
    val cardioTemplates: List<CardioTemplateEntity> = emptyList(),
    val defaultRestSec: Int = 120,
    val defaultTargetRir: Int = 2,
    val exerciseRirOverrides: Map<String, Int> = emptyMap(),
)

data class ExercisePickerState(
    val visible: Boolean = false,
    val query: String = "",
    val rows: List<ExerciseDisplayRow> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SessionEditorViewModel @Inject constructor(
    private val planRepository: PlanRepository,
    private val exerciseDao: ExerciseDao,
    private val preferences: AppPreferences,
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val sessionId: String = savedStateHandle.get<String>("sessionId").orEmpty()
    private val contentLang: String
        get() = contentLanguage(context.resources.configuration.locales[0].language)
    private val refresh = MutableStateFlow(0)

    val state: StateFlow<SessionEditorUiState> = refresh.mapLatest { load() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionEditorUiState())

    private val _picker = MutableStateFlow(ExercisePickerState())
    val picker: StateFlow<ExercisePickerState> = _picker.asStateFlow()
    private var pickerSearchJob: Job? = null

    private suspend fun load(): SessionEditorUiState = coroutineScope {
        val sessionDeferred = async { planRepository.getSession(sessionId) }
        val planExercisesDeferred = async { planRepository.getPlanExercises(sessionId) }
        val cardioDeferred = async { planRepository.getCardioTemplates(sessionId) }
        val restDeferred = async { preferences.defaultRestSec.first() }
        val defaultRirDeferred = async { preferences.defaultTargetRir.first() }
        val rirOverridesDeferred = async { preferences.exerciseRirOverrides.first() }
        val session = sessionDeferred.await() ?: return@coroutineScope SessionEditorUiState(loading = false)
        val planExercises = planExercisesDeferred.await()
        val exerciseIds = planExercises.map { it.exerciseId }.distinct()
        val planExerciseIds = planExercises.map { it.id }
        val setsDeferred = async {
            if (planExerciseIds.isEmpty()) emptyList() else planRepository.getPlanSetsForExercises(planExerciseIds)
        }
        val exercisesDeferred = async {
            if (exerciseIds.isEmpty()) emptyList() else exerciseDao.getByIds(exerciseIds)
        }
        val translationsDeferred = async {
            if (exerciseIds.isEmpty()) emptyList() else exerciseDao.getTranslationsFor(exerciseIds)
        }
        val exercisesById = exercisesDeferred.await().associateBy { it.id }
        val translationsByExercise = translationsDeferred.await().groupBy { it.exerciseId }
        val setsByExercise = setsDeferred.await().groupBy { it.planExerciseId }
        val exercises = planExercises.map { planExercise ->
            val exercise = exercisesById[planExercise.exerciseId]
            val translations = translationsByExercise[planExercise.exerciseId].orEmpty()
            val translated = translations.firstOrNull { it.lang == contentLang }?.name
                ?: translations.firstOrNull { it.lang == "es" }?.name
            PlanExerciseUi(
                exercise = planExercise,
                name = ExerciseNameFormatter.withoutVariant(
                    translated ?: exercise?.nameOriginal ?: planExercise.exerciseId,
                ),
                sets = setsByExercise[planExercise.id].orEmpty(),
                isBodyWeight = BodyWeightLoad.isBodyWeightExercise(exercise?.equipment),
            )
        }
        SessionEditorUiState(
            loading = false,
            session = session,
            exercises = exercises,
            cardioTemplates = cardioDeferred.await(),
            defaultRestSec = restDeferred.await(),
            defaultTargetRir = defaultRirDeferred.await(),
            exerciseRirOverrides = rirOverridesDeferred.await(),
        )
    }

    private fun reload() {
        refresh.value++
    }

    fun updateSessionName(name: String) {
        val session = state.value.session ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            planRepository.updateSession(session.copy(name = name.trim()))
            reload()
        }
    }

    fun openPicker() {
        _picker.value = ExercisePickerState(visible = true)
        searchPicker("")
    }

    fun closePicker() {
        pickerSearchJob?.cancel()
        _picker.value = ExercisePickerState()
    }

    fun searchPicker(query: String) {
        _picker.value = _picker.value.copy(query = query)
        pickerSearchJob?.cancel()
        pickerSearchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(180)
            val normalized = TextNormalizer.normalize(query)
            val lang = contentLang
            val rows = try {
                if (normalized.isBlank()) {
                    exerciseDao.getDisplayPage(lang, limit = 60, offset = 0)
                } else {
                    exerciseDao.search(normalized, lang, limit = 60)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            _picker.value = _picker.value.copy(rows = rows)
        }
    }

    fun pickExercise(exerciseId: String) {
        viewModelScope.launch {
            planRepository.addExerciseToSession(sessionId, exerciseId)
            _picker.value = ExercisePickerState()
            reload()
        }
    }

    fun removeExercise(planExerciseId: String) {
        viewModelScope.launch {
            planRepository.removePlanExercise(planExerciseId)
            reload()
        }
    }

    fun reorderExercises(orderedPlanExerciseIds: List<String>) {
        if (orderedPlanExerciseIds.isEmpty()) return
        viewModelScope.launch {
            planRepository.reorderPlanExercises(sessionId, orderedPlanExerciseIds)
            reload()
        }
    }

    fun updateExercise(planExercise: PlanExerciseEntity) {
        viewModelScope.launch {
            val previous = planRepository.getPlanExercises(sessionId)
                .firstOrNull { it.id == planExercise.id }
                ?.restSec
            planRepository.updatePlanExercise(planExercise)
            if (previous != planExercise.restSec) {
                syncExerciseRestOverride(planExercise.exerciseId, planExercise.restSec)
            }
            reload()
        }
    }

    fun updateExerciseRest(planExercise: PlanExerciseEntity, restSec: Int) {
        viewModelScope.launch {
            val normalized = restSec.coerceIn(0, 1800)
            planRepository.updatePlanExercise(planExercise.copy(restSec = normalized))
            syncExerciseRestOverride(planExercise.exerciseId, normalized)
            reload()
        }
    }

    private suspend fun syncExerciseRestOverride(exerciseId: String, restSec: Int) {
        val base = preferences.defaultRestSec.first()
        if (restSec == base) {
            preferences.removeExerciseRestOverride(exerciseId)
        } else {
            preferences.setExerciseRestOverride(exerciseId, restSec)
        }
    }

    fun updateExerciseTargetRir(planExercise: PlanExerciseEntity, rir: Int?) {
        viewModelScope.launch {
            planRepository.updatePlanExercise(planExercise.copy(targetRir = rir?.coerceIn(0, 10)))
            reload()
        }
    }

    fun addSet(
        planExerciseId: String,
        repMin: Int = 8,
        repMax: Int = 12,
        targetWeightKg: Double? = null,
        targetRir: Int? = null,
        isWarmup: Boolean = false,
        isPerSide: Boolean = false,
    ) {
        viewModelScope.launch {
            planRepository.addSet(
                planExerciseId = planExerciseId,
                repMin = repMin,
                repMax = repMax,
                targetWeightKg = targetWeightKg,
                targetRir = targetRir,
                isWarmup = isWarmup,
                isPerSide = isPerSide,
            )
            reload()
        }
    }

    fun updateSet(set: PlanSetEntity) {
        viewModelScope.launch {
            planRepository.updateSet(set)
            reload()
        }
    }

    fun deleteSet(setId: String) {
        viewModelScope.launch {
            planRepository.deleteSet(setId)
            reload()
        }
    }

    fun addCardioTemplate(type: CardioType, durationMin: Int?, distanceKm: Double?, intensity: Intensity?) {
        viewModelScope.launch {
            planRepository.addCardioTemplate(
                sessionId = sessionId,
                type = type,
                distanceKm = distanceKm,
                durationSec = durationMin?.let { it.coerceAtLeast(1) * 60 },
                intensity = intensity,
            )
            reload()
        }
    }

    fun deleteCardioTemplate(id: String) {
        viewModelScope.launch {
            planRepository.deleteCardioTemplate(id)
            reload()
        }
    }
}
