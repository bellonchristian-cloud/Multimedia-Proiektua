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
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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
    val bodyWeightKg: Double? = null,
    val defaultRestSec: Int = 120,
    val defaultTargetRir: Int = 2,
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
    private var lastFeedbackRestEndMs: Long? = null
    private var lastClearedRestEndMs: Long? = null
    private var timerRefreshJob: Job? = null
    private var searchJob: Job? = null

    init {
        loadOrStart()
        observeTimerState()
        viewModelScope.launch {
            profileDao.observeLatestWeight().collect { log ->
                _state.update { it.copy(bodyWeightKg = log?.weightKg) }
            }
        }
        viewModelScope.launch {
            preferences.defaultRestSec.collect { value ->
                _state.update { it.copy(defaultRestSec = value) }
            }
        }
        viewModelScope.launch {
            preferences.defaultTargetRir.collect { value ->
                _state.update { it.copy(defaultTargetRir = value) }
            }
        }
    }

    private fun tickerFlow() = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }

    private fun observeTimerState() {
        viewModelScope.launch {
            combine(preferences.workoutTimer, tickerFlow()) { snapshot, nowMs -> snapshot to nowMs }
                .collect { (snapshot, nowMs) ->
                    val remainingMs = snapshot.restRemainingMsAt(nowMs)
                    val restActive = snapshot.isResting && remainingMs > 0L
                    _state.update {
                        it.copy(
                            paused = snapshot.sessionPaused,
                            elapsedSec = snapshot.elapsedMsAt(nowMs) / 1000L,
                            restRunning = restActive && !snapshot.sessionPaused,
                            restRemainingSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0),
                            restTotalSec = snapshot.restTotalSec,
                        )
                    }
                    val currentDetail = _state.value.detail
                    if (currentDetail != null && snapshot.sessionId == currentDetail.session.id) {
                        val currentActiveSetId = currentDetail.exercises
                            .firstOrNull { it.exercise.id == snapshot.sessionExerciseId }
                            ?.sets?.firstOrNull { it.log?.completed != true }?.set?.id
                        if (snapshot.activeSetId != null && currentActiveSetId != null &&
                            snapshot.activeSetId != currentActiveSetId &&
                            timerRefreshJob?.isActive != true
                        ) {
                            timerRefreshJob = viewModelScope.launch {
                                refreshDetail(selectExerciseId = snapshot.sessionExerciseId)
                            }
                        }
                    }
                    if (snapshot.isResting && !snapshot.sessionPaused && remainingMs <= 0L && snapshot.restEndMs != null) {
                        if (lastFeedbackRestEndMs != snapshot.restEndMs) {
                            lastFeedbackRestEndMs = snapshot.restEndMs
                            viewModelScope.launch { playRestFinishedFeedback() }
                        }
                        if (lastClearedRestEndMs != snapshot.restEndMs) {
                            lastClearedRestEndMs = snapshot.restEndMs
                            preferences.clearActiveRest()
                        }
                    }
                }
        }
    }

    fun loadOrStart() {
        viewModelScope.launch {
            val defaultRestSec = preferences.defaultRestSec.first()
            val defaultTargetRir = preferences.defaultTargetRir.first()
            _state.update {
                it.copy(
                    loading = true,
                    error = null,
                    defaultRestSec = defaultRestSec,
                    defaultTargetRir = defaultTargetRir,
                )
            }
            runCatching {
                val today = clock.today()
                var active = coroutineScope {
                    val ensureDeferred = async { workoutRepository.ensureSchedule(today) }
                    val activeDeferred = async { workoutRepository.getActiveSession() }
                    ensureDeferred.await()
                    activeDeferred.await()
                }
                if (active == null) {
                    val planned = workoutRepository.getTodayOccurrences(today)
                        .firstOrNull { it.stepType != StepType.REST && it.status == OccurrenceStatus.PLANNED }
                    if (planned != null) {
                        val newId = workoutRepository.startOrResumeSession(planned.id, today)
                        if (newId != null) active = workoutRepository.getActiveSession()
                    }
                }
                if (active == null) {
                    preferences.clearWorkoutSnapshot()
                    WorkoutTimerService.stop(context)
                    _state.update {
                        WorkoutUiState(
                            loading = false,
                            detail = null,
                            bodyWeightKg = it.bodyWeightKg,
                            defaultRestSec = defaultRestSec,
                            defaultTargetRir = defaultTargetRir,
                        )
                    }
                    return@runCatching
                }
                SessionReminderWorker.cancelNotification(context)
                val detail = workoutRepository.getSessionDetail(active.id)
                val firstExerciseId = detail?.exercises?.firstOrNull()?.exercise?.id
                _state.update {
                    WorkoutUiState(
                        loading = false,
                        detail = detail,
                        selectedExerciseId = firstExerciseId,
                        bodyWeightKg = it.bodyWeightKg,
                        defaultRestSec = defaultRestSec,
                        defaultTargetRir = defaultTargetRir,
                    )
                }
                ensureExerciseMetadata(detail)
                syncWorkoutSnapshot(detail, firstExerciseId)
                if (preferences.workoutNotificationsEnabled.first()) {
                    WorkoutTimerService.start(context)
                } else {
                    WorkoutTimerService.stop(context)
                }
                loadComparison(active.id)
            }.onFailure { error ->
                _state.update {
                    WorkoutUiState(
                        loading = false,
                        error = error.message ?: "Error",
                        bodyWeightKg = it.bodyWeightKg,
                        defaultRestSec = defaultRestSec,
                        defaultTargetRir = defaultTargetRir,
                    )
                }
            }
        }
    }

    fun togglePause() {
        viewModelScope.launch {
            preferences.toggleWorkoutPause(System.currentTimeMillis())
        }
    }

    private suspend fun syncWorkoutSnapshot(detail: SessionDetail?, selectedId: String?) {
        val session = detail?.session ?: return
        val exercises = detail.exercises
        val selected = exercises.firstOrNull { it.exercise.id == selectedId } ?: exercises.firstOrNull()
        val selectedIndex = exercises.indexOfFirst { it.exercise.id == selected?.exercise?.id }
        val activeSet = selected?.sets?.firstOrNull { it.log?.completed != true } ?: selected?.sets?.lastOrNull()
        preferences.saveWorkoutSnapshot(
            sessionId = session.id,
            sessionName = session.sessionName,
            sessionStartedAtMs = session.startedAt?.toEpochMilli(),
            exerciseName = selected?.displayName,
            exerciseIndex = if (selectedIndex >= 0) selectedIndex + 1 else 0,
            exerciseTotal = exercises.size,
            setNumber = activeSet?.set?.let { it.setIndex + 1 } ?: 0,
            setTotal = selected?.sets?.size ?: 0,
            setsCompleted = selected?.sets?.count { it.log?.completed == true } ?: 0,
            weightKg = activeSet?.let { it.log?.weightKg ?: it.set.targetWeightKg },
            reps = activeSet?.let { it.log?.reps ?: it.set.repMax },
            sessionExerciseId = selected?.exercise?.id,
            activeSetId = activeSet?.set?.id,
            exerciseSegments = exercises.map { it.sets.size },
            exerciseDone = exercises.map { ex -> ex.sets.isNotEmpty() && ex.sets.all { it.log?.completed == true } },
            progressSets = run {
                val previous = exercises.take(selectedIndex.coerceAtLeast(0)).sumOf { it.sets.size }
                val sets = selected?.sets.orEmpty()
                val pendingIndex = sets.indexOfFirst { it.log?.completed != true }
                previous + if (pendingIndex >= 0) pendingIndex else sets.size
            },
        )
    }

    private suspend fun ensureExerciseMetadata(detail: SessionDetail?) {
        val exercises = detail?.exercises.orEmpty()
        val known = _state.value.exerciseInfo
        val missing = exercises.map { it.exercise.exerciseId }.distinct().filter { it !in known }
        if (missing.isEmpty()) return
        val loaded = coroutineScope {
            missing.map { id ->
                async {
                    val infoDeferred = async {
                        runCatching { workoutRepository.getExerciseChoice(id, "es") }.getOrNull()
                    }
                    val lastDeferred = async {
                        runCatching { workoutRepository.getLastExercisePerformance(id) }.getOrDefault(emptyList())
                    }
                    id to (infoDeferred.await() to lastDeferred.await())
                }
            }.awaitAll()
        }
        val info = loaded.mapNotNull { (id, pair) -> pair.first?.let { id to it } }.toMap()
        val last = loaded.associate { (id, pair) -> id to pair.second }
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
        syncWorkoutSnapshot(detail, validSelection)
        loadComparison(sessionId)
    }

    fun selectExercise(sessionExerciseId: String) {
        if (_state.value.detail?.exercises?.any { it.exercise.id == sessionExerciseId } != true) return
        _state.update { it.copy(selectedExerciseId = sessionExerciseId) }
        viewModelScope.launch { syncWorkoutSnapshot(_state.value.detail, sessionExerciseId) }
    }

    fun nextExercise() {
        val exercises = _state.value.detail?.exercises.orEmpty()
        if (exercises.isEmpty()) return
        val index = exercises.indexOfFirst { it.exercise.id == _state.value.selectedExerciseId }
        val next = exercises.getOrNull(index + 1) ?: return
        _state.update { it.copy(selectedExerciseId = next.exercise.id) }
        viewModelScope.launch { syncWorkoutSnapshot(_state.value.detail, next.exercise.id) }
    }

    fun previousExercise() {
        val exercises = _state.value.detail?.exercises.orEmpty()
        if (exercises.isEmpty()) return
        val index = exercises.indexOfFirst { it.exercise.id == _state.value.selectedExerciseId }
        val prev = exercises.getOrNull(index - 1) ?: return
        _state.update { it.copy(selectedExerciseId = prev.exercise.id) }
        viewModelScope.launch { syncWorkoutSnapshot(_state.value.detail, prev.exercise.id) }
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

    fun updateExerciseRest(sessionExerciseId: String, exerciseId: String, seconds: Int) {
        viewModelScope.launch {
            workoutRepository.updateExerciseRest(sessionExerciseId, seconds)
            preferences.setExerciseRestOverride(exerciseId, seconds)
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
        searchJob?.cancel()
        _state.update { it.copy(exerciseSearchLoading = true) }
        searchJob = viewModelScope.launch {
            val choices = try {
                workoutRepository.searchExercises(query, lang, 40)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            _state.update { it.copy(exerciseChoices = choices, exerciseSearchLoading = false) }
        }
    }

    private suspend fun resumeIfPaused() {
        if (preferences.readWorkoutTimer().sessionPaused) {
            preferences.toggleWorkoutPause(System.currentTimeMillis())
        }
    }

    fun completeSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        restSec: Int,
        notes: String? = null,
        repsRight: Int? = null,
    ) {
        viewModelScope.launch {
            val sessionId = _state.value.detail?.session?.id ?: return@launch
            resumeIfPaused()
            val exerciseData = _state.value.detail?.exercises?.firstOrNull { ex ->
                ex.sets.any { it.set.id == setId }
            }
            val setData = exerciseData?.sets?.firstOrNull { it.set.id == setId }
            workoutRepository.logSet(
                setId = setId,
                weightKg = weightKg,
                reps = reps,
                rir = rir,
                completed = true,
                now = clock.now(),
                notes = notes,
                repsRight = repsRight,
            )
            refreshDetail()
            val effectiveRest = (restSec * cycleRestMultiplier()).roundToInt()
            if (effectiveRest > 0 && preferences.restAutoStart.first()) {
                startRest(
                    sessionId = sessionId,
                    seconds = effectiveRest,
                    setNumber = setData?.set?.let { it.setIndex + 1 } ?: 0,
                    setTotal = exerciseData?.sets?.size ?: 0,
                    reps = reps,
                    weightKg = weightKg,
                )
            }
        }
    }

    fun uncompleteSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        notes: String? = null,
        repsRight: Int? = null,
    ) {
        viewModelScope.launch {
            workoutRepository.logSet(
                setId = setId,
                weightKg = weightKg,
                reps = reps,
                rir = rir,
                completed = false,
                now = clock.now(),
                notes = notes,
                repsRight = repsRight,
            )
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
        repsRight: Int? = null,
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
                repsRight = repsRight ?: existingLog?.repsRight,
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
        repsRight: Int? = null,
    ) {
        viewModelScope.launch {
            workoutRepository.logSet(
                setId = setId,
                weightKg = weightKg,
                reps = reps,
                rir = rir,
                completed = completed,
                now = clock.now(),
                repsRight = repsRight,
            )
            refreshDetail()
        }
    }

    fun updateSetRir(setId: String, rir: Int) {
        viewModelScope.launch {
            val log = _state.value.detail?.exercises
                ?.flatMap { it.sets }
                ?.firstOrNull { it.set.id == setId }?.log
                ?: return@launch
            val value = rir.coerceIn(0, 10)
            if (log.rir == value) return@launch
            workoutRepository.logSet(
                setId = setId,
                weightKg = log.weightKg,
                reps = log.reps,
                rir = value,
                completed = log.completed,
                now = clock.now(),
                notes = log.notes,
                recordPr = false,
                repsRight = log.repsRight,
            )
            refreshDetail()
        }
    }

    fun applyRirToAllLogs(rir: Int) {
        viewModelScope.launch {
            val detail = _state.value.detail ?: return@launch
            val value = rir.coerceIn(0, 10)
            var changed = false
            detail.exercises.flatMap { it.sets }.forEach { setData ->
                val log = setData.log ?: return@forEach
                if (log.rir == value) return@forEach
                workoutRepository.logSet(
                    setId = setData.set.id,
                    weightKg = log.weightKg,
                    reps = log.reps,
                    rir = value,
                    completed = log.completed,
                    now = clock.now(),
                    notes = log.notes,
                    recordPr = false,
                    repsRight = log.repsRight,
                )
                changed = true
            }
            if (changed) refreshDetail()
        }
    }

    fun addExtraSet(sessionExerciseId: String) {
        viewModelScope.launch {
            resumeIfPaused()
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
            preferences.clearWorkoutSnapshot()
            WorkoutTimerService.stop(context)
            SessionReminderWorker.cancelNotification(context)
            onDone()
        }
    }

    fun discardSession(onDone: () -> Unit) {
        viewModelScope.launch {
            val session = _state.value.detail?.session ?: return@launch
            workoutRepository.discardSession(session.id, session.occurrenceId, clock.now())
            preferences.clearWorkoutSnapshot()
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

    private fun startRest(
        sessionId: String,
        seconds: Int,
        setNumber: Int,
        setTotal: Int,
        reps: Int?,
        weightKg: Double?,
    ) {
        val endMs = System.currentTimeMillis() + seconds * 1000L
        viewModelScope.launch {
            preferences.saveActiveRest(
                sessionId = sessionId,
                endEpochMs = endMs,
                totalSec = seconds,
                setNumber = setNumber,
                setTotal = setTotal,
                reps = reps,
                weightKg = weightKg,
            )
        }
    }

    fun startRestNow() {
        viewModelScope.launch {
            val detail = _state.value.detail ?: return@launch
            val selected = detail.exercises.firstOrNull {
                it.exercise.id == _state.value.selectedExerciseId
            } ?: detail.exercises.firstOrNull() ?: return@launch
            val restSec = selected.exercise.restSec
            if (restSec <= 0) return@launch
            resumeIfPaused()
            val effectiveRest = (restSec * cycleRestMultiplier()).roundToInt()
            if (effectiveRest <= 0) return@launch
            startRest(
                sessionId = detail.session.id,
                seconds = effectiveRest,
                setNumber = selected.sets.count { it.log?.completed == true },
                setTotal = selected.sets.size,
                reps = null,
                weightKg = null,
            )
        }
    }

    fun adjustRest(deltaSec: Int) {
        viewModelScope.launch {
            preferences.adjustActiveRest(deltaSec * 1000L, System.currentTimeMillis())
        }
    }

    fun skipRest() {
        viewModelScope.launch { preferences.clearActiveRest() }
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
    }
}
