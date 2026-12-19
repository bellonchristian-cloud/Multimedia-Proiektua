package eus.christian.myapplication.feature.workout

import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.data.PublicStatsSyncManager
import eus.christian.myapplication.domain.engine.CycleEngine
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.ExerciseChoice
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.LastPerformanceSet
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.SessionDetail
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionVolumeComparison
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.repository.WorkoutRepository
import eus.christian.myapplication.service.SessionReminderWorker
import eus.christian.myapplication.service.WorkoutTimerService
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class WorkoutUiState(
    val loading: Boolean = true,
    val detail: SessionDetail? = null,
    val selectedExerciseId: String? = null,
    val restRunning: Boolean = false,
    val restRemainingSec: Int = 0,
    val restTotalSec: Int = 0,
    val paused: Boolean = false,
    val elapsedSec: Long = 0,
    val exerciseInfo: Map<String, ExerciseChoice> = emptyMap(),
    val lastPerformance: Map<String, List<LastPerformanceSet>> = emptyMap(),
    val exerciseChoices: List<ExerciseChoice> = emptyList(),
    val exerciseSearchLoading: Boolean = false,
    val comparison: SessionVolumeComparison? = null,
    val error: String? = null,
)

@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val workoutRepository: WorkoutRepository,
    private val preferences: AppPreferences,
    private val clock: AppClock,
    private val profileDao: ProfileDao,
    private val publicStatsSyncManager: PublicStatsSyncManager,
    private val taxonomy: Taxonomy,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(WorkoutUiState())
    val state: StateFlow<WorkoutUiState> = _state.asStateFlow()
    private var restJob: Job? = null
    private var elapsedJob: Job? = null
    private var pausedAtMs: Long? = null
    private var pausedTotalMs: Long = 0L

    init {
        loadOrStart()
    }

    fun loadOrStart() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching {
                val today = clock.today()
                workoutRepository.ensureSchedule(today)
                var active = workoutRepository.getActiveSession()
                if (active == null) {
                    val planned = workoutRepository.getTodayOccurrences(today)
                        .firstOrNull { it.stepType != StepType.REST && it.status == OccurrenceStatus.PLANNED }
                    if (planned != null) {
                        val newId = workoutRepository.startOrResumeSession(planned.id, today)
                        if (newId != null) active = workoutRepository.getActiveSession()
                    }
                }
                if (active == null) {
                    _state.value = WorkoutUiState(loading = false, detail = null)
                    return@runCatching
                }
                if (preferences.workoutNotificationsEnabled.first()) {
                    WorkoutTimerService.start(context)
                } else {
                    WorkoutTimerService.stop(context)
                }
                SessionReminderWorker.cancelNotification(context)
                pausedAtMs = null
                pausedTotalMs = 0L
                val detail = workoutRepository.getSessionDetail(active.id)
                val firstExerciseId = detail?.exercises?.firstOrNull()?.exercise?.id
                _state.value = WorkoutUiState(
                    loading = false,
                    detail = detail,
                    selectedExerciseId = firstExerciseId,
                    elapsedSec = elapsedSeconds(active.startedAt?.toEpochMilli()),
                )
                ensureExerciseMetadata(detail)
                loadComparison(active.id)
                startElapsedTicker()
                val savedRest = preferences.readActiveRest()
                if (savedRest != null && savedRest.first == active.id && savedRest.second > System.currentTimeMillis()) {
                    val remaining = ((savedRest.second - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(1)
                    runRestTimer(active.id, savedRest.second, remaining)
                } else {
                    preferences.clearActiveRest()
                }
            }.onFailure { error ->
                _state.value = WorkoutUiState(loading = false, error = error.message ?: "Error")
            }
        }
    }

    private fun elapsedSeconds(startedAtMs: Long?): Long {
        val start = startedAtMs ?: return _state.value.elapsedSec
        val now = pausedAtMs ?: System.currentTimeMillis()
        return ((now - start - pausedTotalMs) / 1000L).coerceAtLeast(0)
    }

    private fun startElapsedTicker() {
        elapsedJob?.cancel()
        elapsedJob = viewModelScope.launch {
            while (true) {
                val session = _state.value.detail?.session ?: break
                if (!_state.value.paused) {
                    _state.update { it.copy(elapsedSec = elapsedSeconds(session.startedAt?.toEpochMilli())) }
                }
                delay(500)
            }
        }
    }

    fun togglePause() {
        val session = _state.value.detail?.session ?: return
        val nowMs = System.currentTimeMillis()
        val paused = !_state.value.paused
        if (paused) {
            pausedAtMs = nowMs
        } else {
            pausedAtMs?.let { pausedTotalMs += (nowMs - it).coerceAtLeast(0) }
            pausedAtMs = null
        }
        _state.update {
            it.copy(paused = paused, elapsedSec = elapsedSeconds(session.startedAt?.toEpochMilli()))
        }
    }

    private suspend fun ensureExerciseMetadata(detail: SessionDetail?) {
        val exercises = detail?.exercises.orEmpty()
        val known = _state.value.exerciseInfo
        val missing = exercises.map { it.exercise.exerciseId }.distinct().filter { it !in known }
        if (missing.isEmpty()) return
        val info = missing.associateWith { id ->
            runCatching { workoutRepository.getExerciseChoice(id, "es") }.getOrNull()
        }.filterValues { it != null }.mapValues { it.value!! }
        val last = missing.associateWith { id ->
            runCatching { workoutRepository.getLastExercisePerformance(id) }.getOrDefault(emptyList())
        }
        _state.update {
            it.copy(
                exerciseInfo = it.exerciseInfo + info,
                lastPerformance = it.lastPerformance + last,
            )
        }
    }

    private fun loadComparison(sessionId: String) {
        viewModelScope.launch {
            runCatching { workoutRepository.getSessionVolumeComparison(sessionId) }
                .onSuccess { comparison -> _state.update { it.copy(comparison = comparison) } }
        }
    }

    private suspend fun refreshDetail(selectExerciseId: String? = null) {
        val sessionId = _state.value.detail?.session?.id ?: return
        val detail = workoutRepository.getSessionDetail(sessionId)
        ensureExerciseMetadata(detail)
        val currentSelection = selectExerciseId ?: _state.value.selectedExerciseId
        val validSelection = detail?.exercises?.firstOrNull { it.exercise.id == currentSelection }?.exercise?.id
            ?: detail?.exercises?.firstOrNull()?.exercise?.id
        _state.update { it.copy(detail = detail, selectedExerciseId = validSelection) }
        loadComparison(sessionId)
    }

    fun selectExercise(sessionExerciseId: String) {
        if (_state.value.detail?.exercises?.any { it.exercise.id == sessionExerciseId } != true) return
        _state.update { it.copy(selectedExerciseId = sessionExerciseId) }
    }

    fun nextExercise() {
        val exercises = _state.value.detail?.exercises.orEmpty()
        if (exercises.isEmpty()) return
        val index = exercises.indexOfFirst { it.exercise.id == _state.value.selectedExerciseId }
        val next = exercises.getOrNull(index + 1) ?: return
        _state.update { it.copy(selectedExerciseId = next.exercise.id) }
    }

    fun previousExercise() {
        val exercises = _state.value.detail?.exercises.orEmpty()
        if (exercises.isEmpty()) return
        val index = exercises.indexOfFirst { it.exercise.id == _state.value.selectedExerciseId }
        val prev = exercises.getOrNull(index - 1) ?: return
        _state.update { it.copy(selectedExerciseId = prev.exercise.id) }
    }

    fun moveExercise(sessionExerciseId: String, delta: Int) {
        val exercises = _state.value.detail?.exercises.orEmpty().map { it.exercise.id }
        val index = exercises.indexOf(sessionExerciseId)
        val target = index + delta
        if (index < 0 || target !in exercises.indices) return
        val reordered = exercises.toMutableList().apply {
            val item = removeAt(index)
            add(target, item)
        }
        viewModelScope.launch {
            workoutRepository.updateExerciseOrder(_state.value.detail!!.session.id, reordered)
            refreshDetail()
        }
    }

    fun removeExercise(sessionExerciseId: String) {
        viewModelScope.launch {
            workoutRepository.removeSessionExercise(sessionExerciseId)
            refreshDetail()
        }
    }

    fun swapExercise(sessionExerciseId: String, newExerciseId: String) {
        viewModelScope.launch {
            workoutRepository.swapSessionExercise(sessionExerciseId, newExerciseId)
            _state.update {
                it.copy(
                    exerciseInfo = it.exerciseInfo - (it.detail?.exercises?.firstOrNull { ex -> ex.exercise.id == sessionExerciseId }?.exercise?.exerciseId ?: ""),
                )
            }
            refreshDetail()
        }
    }

    fun addExercise(exerciseId: String) {
        viewModelScope.launch {
            val sessionId = _state.value.detail?.session?.id ?: return@launch
            val newId = workoutRepository.addExerciseToSession(sessionId, exerciseId)
            refreshDetail(selectExerciseId = newId)
        }
    }

    fun searchExercises(query: String, lang: String) {
        _state.update { it.copy(exerciseSearchLoading = true) }
        viewModelScope.launch {
            val choices = runCatching { workoutRepository.searchExercises(query, lang, 40) }
                .getOrDefault(emptyList())
            _state.update { it.copy(exerciseChoices = choices, exerciseSearchLoading = false) }
        }
    }

    fun completeSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        restSec: Int,
        notes: String? = null,
    ) {
        viewModelScope.launch {
            val sessionId = _state.value.detail?.session?.id ?: return@launch
            workoutRepository.logSet(setId, weightKg, reps, rir, completed = true, now = clock.now(), notes = notes)
            refreshDetail()
            val effectiveRest = (restSec * cycleRestMultiplier()).roundToInt()
            if (effectiveRest > 0) startRest(sessionId, effectiveRest)
        }
    }

    fun uncompleteSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        notes: String? = null,
    ) {
        viewModelScope.launch {
            workoutRepository.logSet(setId, weightKg, reps, rir, completed = false, now = clock.now(), notes = notes)
            refreshDetail()
        }
    }

    fun updateSetOptions(
        setId: String,
        setType: SetType,
        restSec: Int?,
        rir: Int?,
        notes: String?,
        weightKg: Double?,
        reps: Int?,
    ) {
        viewModelScope.launch {
            val existingLog = _state.value.detail?.exercises
                ?.flatMap { it.sets }
                ?.firstOrNull { it.set.id == setId }?.log
            workoutRepository.updateSetType(setId, setType, restSec)
            workoutRepository.logSet(
                setId = setId,
                weightKg = weightKg ?: existingLog?.weightKg,
                reps = reps ?: existingLog?.reps,
                rir = rir,
                completed = existingLog?.completed == true,
                now = clock.now(),
                notes = notes,
            )
            refreshDetail()
        }
    }

    fun updateSetDraft(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        completed: Boolean,
    ) {
        viewModelScope.launch {
            workoutRepository.logSet(setId, weightKg, reps, rir, completed, clock.now())
            refreshDetail()
        }
    }

    fun addExtraSet(sessionExerciseId: String) {
        viewModelScope.launch {
            workoutRepository.addExtraSet(sessionExerciseId)
            refreshDetail()
        }
    }

    fun deleteSet(setId: String) {
        viewModelScope.launch {
            workoutRepository.deleteSessionSet(setId)
            refreshDetail()
        }
    }

    fun toggleLightSession() {
        viewModelScope.launch {
            val session = _state.value.detail?.session ?: return@launch
            workoutRepository.setSessionLight(session.id, !session.isLight, clock.now())
            refreshDetail()
        }
    }

    fun logCardio(
        type: CardioType,
        distanceKm: Double?,
        durationSec: Int,
        avgHeartRateBpm: Int?,
        intensity: Intensity,
        notes: String?,
    ) {
        viewModelScope.launch {
            val sessionId = _state.value.detail?.session?.id ?: return@launch
            workoutRepository.logCardio(
                workoutSessionId = sessionId,
                type = type,
                distanceKm = distanceKm,
                durationSec = durationSec,
                avgHeartRateBpm = avgHeartRateBpm,
                intensity = intensity,
                notes = notes,
                now = clock.now(),
                today = clock.today(),
            )
            refreshDetail()
        }
    }

    fun finishSession(onDone: () -> Unit) {
        viewModelScope.launch {
            val session = _state.value.detail?.session ?: return@launch
            workoutRepository.finishSession(session.id, clock.today(), clock.now())
            publicStatsSyncManager.triggerSessionFinishedSync()
            restJob?.cancel()
            elapsedJob?.cancel()
            preferences.clearActiveRest()
            WorkoutTimerService.stop(context)
            SessionReminderWorker.cancelNotification(context)
            onDone()
        }
    }

    fun discardSession(onDone: () -> Unit) {
        viewModelScope.launch {
            val session = _state.value.detail?.session ?: return@launch
            workoutRepository.discardSession(session.id, session.occurrenceId, clock.now())
            restJob?.cancel()
            elapsedJob?.cancel()
            preferences.clearActiveRest()
            WorkoutTimerService.stop(context)
            SessionReminderWorker.cancelNotification(context)
            onDone()
        }
    }

    private suspend fun cycleRestMultiplier(): Double {
        val profile = profileDao.getProfile() ?: return 1.0
        if (profile.sex != Sex.FEMALE) return 1.0
        val settings = preferences.cycleSettings.first()
        return CycleEngine.evaluate(settings, clock.today()).impact.restMultiplier
    }

    private fun startRest(sessionId: String, seconds: Int) {
        val endMs = System.currentTimeMillis() + seconds * 1000L
        viewModelScope.launch { preferences.saveActiveRest(sessionId, endMs) }
        runRestTimer(sessionId, endMs, seconds)
    }

    private fun runRestTimer(sessionId: String, endMs: Long, totalSec: Int) {
        restJob?.cancel()
        restJob = viewModelScope.launch {
            while (true) {
                val remaining = ((endMs - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
                _state.update {
                    it.copy(
                        restRunning = remaining > 0,
                        restRemainingSec = remaining,
                        restTotalSec = totalSec,
                    )
                }
                if (remaining <= 0) {
                    preferences.clearActiveRest()
                    playRestFinishedFeedback()
                    break
                }
                delay(250)
            }
        }
    }

    fun adjustRest(deltaSec: Int) {
        val sessionId = _state.value.detail?.session?.id ?: return
        val current = _state.value.restRemainingSec
        val newRemaining = (current + deltaSec).coerceAtLeast(0)
        if (newRemaining == 0) {
            skipRest()
            return
        }
        val endMs = System.currentTimeMillis() + newRemaining * 1000L
        viewModelScope.launch { preferences.saveActiveRest(sessionId, endMs) }
        runRestTimer(sessionId, endMs, maxOf(_state.value.restTotalSec, newRemaining))
    }

    fun skipRest() {
        restJob?.cancel()
        viewModelScope.launch { preferences.clearActiveRest() }
        _state.update { it.copy(restRunning = false, restRemainingSec = 0, restTotalSec = 0) }
    }

    fun muscleLabel(muscleId: String?, lang: String): String? =
        muscleId?.let { taxonomy.muscleLabel(it, lang) }

    private suspend fun playRestFinishedFeedback() {
        if (preferences.soundEnabled.first()) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(context, uri)?.play()
            }
        }
        if (preferences.hapticsEnabled.first()) {
            runCatching {
                val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    manager.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(350L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(350L)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        restJob?.cancel()
        elapsedJob?.cancel()
    }
}
