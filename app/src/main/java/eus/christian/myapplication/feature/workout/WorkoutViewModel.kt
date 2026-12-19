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
import eus.christian.myapplication.domain.engine.CycleEngine
import eus.christian.myapplication.data.PublicStatsSyncManager
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.SessionDetail
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.repository.WorkoutRepository
import eus.christian.myapplication.service.SessionReminderWorker
import eus.christian.myapplication.service.WorkoutTimerService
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
    val restRunning: Boolean = false,
    val restRemainingSec: Int = 0,
    val restTotalSec: Int = 0,
    val error: String? = null,
)

@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val workoutRepository: WorkoutRepository,
    private val preferences: AppPreferences,
    private val clock: AppClock,
    private val profileDao: ProfileDao,
    private val publicStatsSyncManager: PublicStatsSyncManager,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(WorkoutUiState())
    val state: StateFlow<WorkoutUiState> = _state.asStateFlow()
    private var restJob: Job? = null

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
                        .firstOrNull { it.stepType != eus.christian.myapplication.domain.model.StepType.REST && it.status == eus.christian.myapplication.domain.model.OccurrenceStatus.PLANNED }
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
                val detail = workoutRepository.getSessionDetail(active.id)
                _state.value = WorkoutUiState(loading = false, detail = detail)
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

    private suspend fun refreshDetail() {
        val sessionId = _state.value.detail?.session?.id ?: return
        val detail = workoutRepository.getSessionDetail(sessionId)
        _state.update { it.copy(detail = detail) }
    }

    fun completeSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        restSec: Int,
    ) {
        viewModelScope.launch {
            val sessionId = _state.value.detail?.session?.id ?: return@launch
            workoutRepository.logSet(setId, weightKg, reps, rir, completed = true, now = clock.now())
            refreshDetail()
            val effectiveRest = (restSec * cycleRestMultiplier()).roundToInt()
            if (effectiveRest > 0) startRest(sessionId, effectiveRest)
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
    }
}
