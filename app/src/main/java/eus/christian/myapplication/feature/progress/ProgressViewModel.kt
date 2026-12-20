package eus.christian.myapplication.feature.progress

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.database.dao.ProgressDao
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.BodyWeightLogEntity
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.StepDayEntity
import eus.christian.myapplication.core.database.entity.UserProfileEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.health.HealthConnectManager
import eus.christian.myapplication.data.AchievementEvaluator
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.engine.MuscleEffectiveSetEngine
import eus.christian.myapplication.domain.engine.MuscleSetShare
import eus.christian.myapplication.domain.engine.MuscleVolumeEngine
import eus.christian.myapplication.domain.engine.BodyWeightLoad
import eus.christian.myapplication.domain.engine.CalendarDayMark
import eus.christian.myapplication.domain.engine.ConsistencyEngine
import eus.christian.myapplication.domain.engine.CycleEngine
import eus.christian.myapplication.domain.engine.LiftPattern
import eus.christian.myapplication.domain.engine.OccurrenceInput
import eus.christian.myapplication.domain.engine.PeriodConsistency
import eus.christian.myapplication.domain.engine.PredictionConfidence
import eus.christian.myapplication.domain.engine.ProgressionConfig
import eus.christian.myapplication.domain.engine.RepPredictionEngine
import eus.christian.myapplication.domain.engine.StrengthLevel
import eus.christian.myapplication.domain.engine.StrengthLevelEngine
import eus.christian.myapplication.domain.engine.WorkingSetInput
import eus.christian.myapplication.domain.model.CycleState
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.SessionSetData
import java.time.Duration
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.model.StepSource
import eus.christian.myapplication.domain.repository.PlanRepository
import eus.christian.myapplication.domain.repository.RecoveryRepository
import eus.christian.myapplication.domain.repository.WorkoutRepository
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProgressionSuggestionUi(
    val exerciseName: String,
    val weightKg: Double?,
    val repsMin: Int,
    val repsMax: Int,
    val confidence: PredictionConfidence,
    val lightWarning: Boolean,
    val recoveryWarning: Boolean,
    val cycleWarning: Boolean,
    val hasHistory: Boolean,
)

data class StrengthLevelUi(
    val pattern: LiftPattern,
    val level: StrengthLevel?,
)

data class PrUi(
    val exerciseName: String,
    val type: PrType,
    val value: Double,
    val weightKg: Double,
    val reps: Int,
    val achievedAt: Instant,
)

data class HistorySessionOption(
    val planSessionId: String,
    val planName: String,
    val sessionName: String,
)
data class MuscleVolumeUi(
    val muscleId: String,
    val volumeKg: Double,
)
data class EffectiveSetUi(
    val muscleId: String,
    val totalSets: Double,
    val directSets: Double,
    val indirectSets: Double,
)

data class CalendarMonthStats(
    val month: YearMonth,
    val workouts: Int,
    val sets: Int,
    val volumeKg: Double,
    val durationMinutes: Int,
    val workoutsDelta: Int,
)

data class ProgressUiState(
    val loading: Boolean = true,
    val sessions: List<WorkoutSessionEntity> = emptyList(),
    val cardioLogs: List<CardioLogEntity> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val weekly: PeriodConsistency? = null,
    val monthly: PeriodConsistency? = null,
    val streak: Int = 0,
    val calendarMarks: Map<LocalDate, CalendarDayMark> = emptyMap(),
    val currentMonth: YearMonth = YearMonth.now(),
    val calendarMonthStats: CalendarMonthStats? = null,
    val calendarMonthConsistency: PeriodConsistency? = null,
    val calendarCanGoNext: Boolean = false,
    val suggestions: List<ProgressionSuggestionUi> = emptyList(),
    val prs: List<PrUi> = emptyList(),
    val strengthLevels: List<StrengthLevelUi> = emptyList(),
    val sex: Sex = Sex.UNSPECIFIED,
    val bodyWeightKg: Double? = null,
    val hasProfile: Boolean = false,
    val stepDays: List<StepDayEntity> = emptyList(),
    val stepDailyGoal: Int = 10_000,
    val stepWeeklyGoal: Int = 70_000,
    val unlockedAchievements: Set<String> = emptySet(),
    val totalSessions: Int = 0,
    val cycleState: CycleState? = null,
    val muscleVolumes: List<MuscleVolumeUi> = emptyList(),
    val effectiveSets: List<EffectiveSetUi> = emptyList(),
    val historyDay: DayHistoryDetail? = null,
    val historyDayLoading: Boolean = false,
    val historyDayCanRepeat: Boolean = false,
    val historyExercisePicker: HistoryExercisePickerState = HistoryExercisePickerState(),
    val historySessionOptions: List<HistorySessionOption> = emptyList(),
    val historySessionPickerVisible: Boolean = false,
)

@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val database: AppDatabase,
    private val workoutRepository: WorkoutRepository,
    private val planRepository: PlanRepository,
    private val recoveryRepository: RecoveryRepository,
    private val workoutDao: WorkoutDao,
    private val planDao: PlanDao,
    private val profileDao: ProfileDao,
    private val progressDao: ProgressDao,
    private val stepsDao: StepsDao,
    private val exerciseDao: eus.christian.myapplication.core.database.dao.ExerciseDao,
    private val taxonomy: Taxonomy,
    private val preferences: AppPreferences,
    private val clock: AppClock,
    private val healthConnectManager: HealthConnectManager,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val contentLang: String
        get() = contentLanguage(context.resources.configuration.locales[0].language)
    private val _state = MutableStateFlow(ProgressUiState())
    val state: StateFlow<ProgressUiState> = _state.asStateFlow()
    private var occurrenceInputs: List<OccurrenceInput> = emptyList()
    private var selectedCalendarMonth: YearMonth? = null
    private var refreshJob: Job? = null
    private var historyPickerSearchJob: Job? = null
    private var overviewMode = false
    private var fullCollectorsStarted = false

    private data class ConsistencyCore(
        val today: LocalDate,
        val weekly: PeriodConsistency,
        val monthly: PeriodConsistency,
        val streak: Int,
        val currentMonth: YearMonth,
        val latestMonth: YearMonth,
        val marks: Map<LocalDate, CalendarDayMark>,
        val calendarConsistency: PeriodConsistency?,
        val calendarStats: CalendarMonthStats?,
    )

    init {
        viewModelScope.launch {
            workoutRepository.observeSessions().collect { sessions ->
                _state.update {
                    it.copy(
                        sessions = sessions.filter { s -> s.status == SessionStatus.COMPLETED },
                        totalSessions = sessions.count { s -> s.status == SessionStatus.COMPLETED },
                    )
                }
            }
        }
        viewModelScope.launch {
            stepsDao.observeRecentDays(30).collect { days ->
                _state.update { it.copy(stepDays = days) }
            }
        }
        viewModelScope.launch {
            preferences.stepDailyGoal.collect { goal ->
                _state.update { it.copy(stepDailyGoal = goal) }
            }
        }
        viewModelScope.launch {
            preferences.stepWeeklyGoal.collect { goal ->
                _state.update { it.copy(stepWeeklyGoal = goal) }
            }
        }
    }

    private fun ensureFullCollectors() {
        if (fullCollectorsStarted) return
        fullCollectorsStarted = true
        viewModelScope.launch {
            workoutRepository.observeCardioLogs().collect { logs ->
                _state.update { it.copy(cardioLogs = logs) }
            }
        }
        viewModelScope.launch {
            progressDao.observeAchievements().collect { states ->
                _state.update { it.copy(unlockedAchievements = states.filter { s -> s.unlockedAt != null }.map { s -> s.achievementId }.toSet()) }
            }
        }
    }

    private fun refreshCurrentMode() {
        if (overviewMode) refreshOverview() else refresh()
    }

    /** Carga ligera para Inicio: consistencia/calendario y pasos, sin métricas pesadas de Rendimiento. */
    fun refreshOverview() {
        overviewMode = true
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            withContext(Dispatchers.Default) {
                val today = clock.today()
                val bodyWeightDeferred = async { profileDao.getLatestWeight()?.weightKg }
                val core = loadConsistencyCore(today)
                val bodyWeight = bodyWeightDeferred.await()
                refreshSteps()
                _state.update {
                    it.copy(
                        loading = false,
                        today = core.today,
                        weekly = core.weekly,
                        monthly = core.monthly,
                        streak = core.streak,
                        calendarMarks = core.marks,
                        currentMonth = core.currentMonth,
                        calendarMonthStats = core.calendarStats,
                        calendarMonthConsistency = core.calendarConsistency,
                        calendarCanGoNext = core.currentMonth < core.latestMonth,
                        bodyWeightKg = bodyWeight,
                    )
                }
            }
        }
    }

    private suspend fun loadConsistencyCore(today: LocalDate): ConsistencyCore {
        runCatching { workoutRepository.ensureSchedule(today) }
        val occurrences = workoutDao.getOccurrencesBetween(LocalDate.of(2000, 1, 1), today)
        val inputs = occurrences.map { OccurrenceInput(it.plannedDate, it.status, it.stepType) }
        occurrenceInputs = inputs
        val weekly = ConsistencyEngine.weekly(inputs, today)
        val monthly = ConsistencyEngine.monthly(inputs, today)
        val streak = ConsistencyEngine.streak(inputs, today)
        val latestMonth = YearMonth.from(today)
        val currentMonth = selectedCalendarMonth
            ?.takeIf { !it.isAfter(latestMonth) }
            ?: latestMonth
        selectedCalendarMonth = currentMonth
        val marks = ConsistencyEngine.calendarMarks(inputs, currentMonth, today)
        val calendarConsistency = ConsistencyEngine.monthly(inputs, today, currentMonth)
        val calendarStats = computeCalendarMonthStats(currentMonth)
        return ConsistencyCore(
            today = today,
            weekly = weekly,
            monthly = monthly,
            streak = streak,
            currentMonth = currentMonth,
            latestMonth = latestMonth,
            marks = marks,
            calendarConsistency = calendarConsistency,
            calendarStats = calendarStats,
        )
    }

    fun refresh() {
        overviewMode = false
        ensureFullCollectors()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            withContext(Dispatchers.Default) {
            val today = clock.today()
            val now = clock.now()
            val profileDeferred = async { profileDao.getProfile() }
            val latestWeightDeferred = async { profileDao.getLatestWeight() }
            val rawPrsDeferred = async { progressDao.getAllPrs() }
            val activePlanDeferred = async { planDao.getActivePlan() }
            val totalSessionsDeferred = async {
                workoutDao.countSessionsWithStatus(SessionStatus.COMPLETED)
            }
            val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val volumeRowsDeferred = async { workoutDao.getVolumeSetRows() }
            val weekSetRowsDeferred = async {
                workoutDao.getCompletedWorkingSetRows(weekStart, weekStart.plusDays(6))
            }
            val core = loadConsistencyCore(today)
            val profile = profileDeferred.await()
            val latestWeight = latestWeightDeferred.await()
            val sex = profile?.sex ?: Sex.UNSPECIFIED
            val bodyWeight = latestWeight?.weightKg
            val cycleState = if (sex == Sex.FEMALE) {
                CycleEngine.evaluate(preferences.cycleSettings.first(), today)
            } else {
                null
            }
            val cyclePerformanceFactor = cycleState?.impact?.performanceFactor ?: 1.0
            refreshSteps()

            suspend fun loadNames(ids: List<String>): Map<String, String> {
                if (ids.isEmpty()) return emptyMap()
                val names = mutableMapOf<String, String>()
                ids.distinct().chunked(800).forEach { chunk ->
                    exerciseDao.getLocalizedNames(chunk, contentLang).forEach { row ->
                        names[row.exerciseId] = ExerciseNameFormatter.withoutVariant(row.name)
                    }
                }
                return names
            }
            suspend fun loadExercises(ids: List<String>): Map<String, ExerciseEntity> {
                if (ids.isEmpty()) return emptyMap()
                val exercises = mutableMapOf<String, ExerciseEntity>()
                ids.distinct().chunked(800).forEach { chunk ->
                    exerciseDao.getByIds(chunk).forEach { exercises[it.id] = it }
                }
                return exercises
            }
            suspend fun loadMuscles(ids: List<String>): Map<String, List<ExerciseMuscleEntity>> {
                if (ids.isEmpty()) return emptyMap()
                val muscles = mutableMapOf<String, MutableList<ExerciseMuscleEntity>>()
                ids.distinct().chunked(800).forEach { chunk ->
                    exerciseDao.getMusclesForExercises(chunk).forEach { muscle ->
                        muscles.getOrPut(muscle.exerciseId) { mutableListOf() }.add(muscle)
                    }
                }
                return muscles
            }

            val rawPrs = rawPrsDeferred.await().filter { it.type != PrType.MAX_REPS }
            val rawPrExercises = loadExercises(rawPrs.map { it.exerciseId }.distinct())
            val strengthPrs = rawPrs.filter { rawPrExercises[it.exerciseId]?.isStretch != true }
            val prNames = loadNames(strengthPrs.map { it.exerciseId })
            val prUis = strengthPrs.map { pr ->
                PrUi(
                    exerciseName = prNames[pr.exerciseId] ?: pr.exerciseId,
                    type = pr.type,
                    value = pr.value,
                    weightKg = pr.weightKg,
                    reps = pr.reps,
                    achievedAt = pr.achievedAt,
                )
            }
            val strengthLevels = LiftPattern.entries.map { pattern ->
                val bestE1rm = strengthPrs
                    .filter { it.exerciseId in pattern.exerciseIds && it.type == PrType.MAX_E1RM }
                    .maxOfOrNull { it.value }
                val level = if (bestE1rm != null && bodyWeight != null) {
                    StrengthLevelEngine.levelFor(pattern, bestE1rm, bodyWeight, sex)
                } else {
                    null
                }
                StrengthLevelUi(pattern, level)
            }

            val activePlan = activePlanDeferred.await()
            val todayOccurrence = if (activePlan != null) {
                workoutDao.getOccurrencesForPlanDate(activePlan.id, today).firstOrNull {
                    it.stepType != StepType.REST &&
                        (it.status == OccurrenceStatus.PLANNED || it.status == OccurrenceStatus.IN_PROGRESS)
                }
            } else {
                null
            }
            val suggestions = buildList {
                val planSessionId = todayOccurrence?.planSessionId
                if (planSessionId != null) {
                    val planExercises = planDao.getExercises(planSessionId)
                    if (planExercises.isNotEmpty()) {
                        val planExerciseIds = planExercises.map { it.exerciseId }.distinct()
                        val planExerciseById = loadExercises(planExerciseIds)
                        val planMuscles = loadMuscles(planExerciseIds)
                        val planNames = loadNames(planExerciseIds)
                        val planSetsByExercise = planDao.getSetsForExercises(planExercises.map { it.id })
                            .groupBy { it.planExerciseId }
                        val recentRowsByExercise = coroutineScope {
                            planExercises.map { planExercise ->
                                async {
                                    planExercise.exerciseId to
                                        workoutDao.getRecentCompletedSetsForExercise(planExercise.exerciseId)
                                }
                            }.awaitAll().toMap()
                        }
                        val overview = recoveryRepository.getOverview(now, today)
                        planExercises.forEach { planExercise ->
                            val exercise = planExerciseById[planExercise.exerciseId]
                            val planSets = planSetsByExercise[planExercise.id].orEmpty()
                            val workingPlanSets = planSets.filter { !it.isWarmup }.ifEmpty { planSets }
                            val firstSet = workingPlanSets.firstOrNull() ?: return@forEach
                            val increment = planExercise.weightIncrementKg ?: defaultIncrementForEquipment(exercise?.equipment)
                            val config = ProgressionConfig(
                                repMin = firstSet.repMin,
                                repMax = firstSet.repMax,
                                targetRir = firstSet.targetRir ?: planExercise.targetRir ?: 2,
                                incrementKg = increment,
                                enabled = planExercise.progressionEnabled,
                            )
                            val recentRows = recentRowsByExercise[planExercise.exerciseId].orEmpty()
                            val lastSessionId = recentRows.firstOrNull()?.sessionId
                            val lastSessionRows = recentRows.filter { it.sessionId == lastSessionId }
                            val workingInputs = lastSessionRows.map {
                                WorkingSetInput(it.reps, it.rir, it.weightKg, completed = true, isWarmup = it.isWarmup)
                            }
                            val recentSessionsCount = recentRows.map { it.sessionId }.distinct().size
                            val latestAt = lastSessionRows.mapNotNull { it.completedAt }.maxOrNull()
                            val daysSince = latestAt?.let { Duration.between(it, now).toDays() }
                            val primaryMuscle = planMuscles[planExercise.exerciseId].orEmpty()
                                .firstOrNull { it.role == ExerciseRole.PRIMARY }?.muscleId
                            val recoveryPercent = primaryMuscle?.let { overview.muscles[it]?.recoveryPercent }
                            val prediction = RepPredictionEngine.predict(
                                config = config,
                                sets = workingInputs,
                                plannedWorkingSets = workingPlanSets.size.takeIf { it > 0 },
                                daysSinceLastSession = daysSince,
                                recoveryPercent = recoveryPercent,
                                recentSessionsWithData = recentSessionsCount,
                                performanceFactor = cyclePerformanceFactor,
                            )
                            add(
                                ProgressionSuggestionUi(
                                    exerciseName = planNames[planExercise.exerciseId] ?: planExercise.exerciseId,
                                    weightKg = prediction.suggestedWeightKg,
                                    repsMin = prediction.repsMin,
                                    repsMax = prediction.repsMax,
                                    confidence = prediction.confidence,
                                    lightWarning = prediction.usesLightWarning,
                                    recoveryWarning = prediction.usesRecoveryWarning,
                                    cycleWarning = prediction.usesCycleWarning,
                                    hasHistory = workingInputs.any { it.completed },
                                ),
                            )
                        }
                    }
                }
            }

            val unlocked = runCatching {
                AchievementEvaluator.evaluateAll(
                    database = database,
                    now = now,
                    today = today,
                    occurrenceInputs = occurrenceInputs,
                ).unlockedIds
            }.getOrElse {
                progressDao.getAchievements()
                    .filter { it.unlockedAt != null }
                    .map { it.achievementId }
                    .toSet()
            }

            val volumeRows = volumeRowsDeferred.await()
            val weekSetRows = weekSetRowsDeferred.await()
            val metricExerciseIds = (volumeRows.map { it.exerciseId } + weekSetRows.map { it.exerciseId }).distinct()
            val metricExercisesById = loadExercises(metricExerciseIds)
            val metricMusclesByExercise = loadMuscles(metricExerciseIds)
            val sharesByExercise = volumeRows.map { it.exerciseId }.distinct().associateWith { exerciseId ->
                val exercise = metricExercisesById[exerciseId]
                if (exercise == null) {
                    emptyMap()
                } else {
                    MuscleActivationEngine.volumeShares(
                        ExerciseActivationContext(
                            nameOriginal = exercise.nameOriginal,
                            target = exercise.target,
                            muscleGroup = exercise.muscleGroup,
                            equipment = exercise.equipment,
                            category = exercise.category,
                            bodyPart = exercise.bodyPart,
                        ),
                        metricMusclesByExercise[exerciseId].orEmpty(),
                    )
                }
            }
            val muscleVolumes = MuscleVolumeEngine.aggregate(
                sets = volumeRows.map {
                    val left = it.reps ?: 0
                    val right = it.repsRight ?: left
                    val totalReps = if (it.isPerSide) left + right else left
                    MuscleVolumeEngine.VolumeSet(
                        exerciseId = it.exerciseId,
                        weightKg = BodyWeightLoad.effectiveWeightKg(
                            enteredWeightKg = it.weightKg,
                            bodyWeightKg = bodyWeight,
                            isBodyWeight = BodyWeightLoad.isBodyWeightExercise(it.equipment),
                        ),
                        reps = totalReps,
                        isPerSide = false,
                    )
                },
                sharesByExercise = sharesByExercise,
            ).entries
                .sortedByDescending { it.value }
                .take(12)
                .map { MuscleVolumeUi(it.key, it.value) }

            val weekSharesByExercise = weekSetRows.map { it.exerciseId }.distinct().associateWith { exerciseId ->
                val exercise = metricExercisesById[exerciseId]
                if (exercise == null) {
                    emptyMap()
                } else {
                    val activationContext = ExerciseActivationContext(
                        nameOriginal = exercise.nameOriginal,
                        target = exercise.target,
                        muscleGroup = exercise.muscleGroup,
                        equipment = exercise.equipment,
                        category = exercise.category,
                        bodyPart = exercise.bodyPart,
                    )
                    MuscleActivationEngine.parts(activationContext, metricMusclesByExercise[exerciseId].orEmpty())
                        .associate { part ->
                            part.muscleId to MuscleSetShare(part.stimulus, part.role)
                        }
                }
            }
            val effectiveSets = MuscleEffectiveSetEngine.aggregate(
                sets = weekSetRows.map {
                    MuscleEffectiveSetEngine.CompletedSet(
                        exerciseId = it.exerciseId,
                        isPerSide = it.isPerSide,
                    )
                },
                sharesByExercise = weekSharesByExercise,
            ).entries
                .sortedByDescending { it.value.totalSets }
                .take(15)
                .map { (muscleId, totals) ->
                    EffectiveSetUi(
                        muscleId = muscleId,
                        totalSets = totals.totalSets,
                        directSets = totals.directSets,
                        indirectSets = totals.indirectSets,
                    )
                }

            val totalSessions = totalSessionsDeferred.await()
            _state.update {
                it.copy(
                    loading = false,
                    today = core.today,
                    weekly = core.weekly,
                    monthly = core.monthly,
                    streak = core.streak,
                    calendarMarks = core.marks,
                    currentMonth = core.currentMonth,
                    calendarMonthStats = core.calendarStats,
                    calendarMonthConsistency = core.calendarConsistency,
                    calendarCanGoNext = core.currentMonth < core.latestMonth,
                    suggestions = suggestions,
                    prs = prUis,
                    strengthLevels = strengthLevels,
                    sex = sex,
                    bodyWeightKg = bodyWeight,
                    hasProfile = profile != null && bodyWeight != null && sex != Sex.UNSPECIFIED,
                    unlockedAchievements = unlocked,
                    totalSessions = totalSessions,
                    cycleState = cycleState,
                    muscleVolumes = muscleVolumes,
                    effectiveSets = effectiveSets,
                )
            }
            }
        }
    }

    fun shiftCalendarMonth(delta: Long) {
        viewModelScope.launch {
            val today = clock.today()
            val latest = YearMonth.from(today)
            val base = _state.value.currentMonth.takeIf { !it.isAfter(latest) } ?: latest
            val target = base.plusMonths(delta)
            if (target.isAfter(latest)) return@launch
            applyCalendarMonth(target, today, latest)
        }
    }

    fun selectCalendarMonth(target: YearMonth) {
        viewModelScope.launch {
            val today = clock.today()
            val latest = YearMonth.from(today)
            val safeTarget = if (target.isAfter(latest)) latest else target
            applyCalendarMonth(safeTarget, today, latest)
        }
    }

    private suspend fun applyCalendarMonth(target: YearMonth, today: LocalDate, latest: YearMonth) {
        selectedCalendarMonth = target
        val marks = ConsistencyEngine.calendarMarks(occurrenceInputs, target, today)
        val consistency = ConsistencyEngine.monthly(occurrenceInputs, today, target)
        val stats = computeCalendarMonthStats(target)
        _state.update {
            it.copy(
                currentMonth = target,
                calendarMarks = marks,
                calendarMonthConsistency = consistency,
                calendarMonthStats = stats,
                calendarCanGoNext = target < latest,
            )
        }
    }

    private suspend fun computeCalendarMonthStats(month: YearMonth): CalendarMonthStats =
        coroutineScope {
            val from = month.atDay(1)
            val to = month.atEndOfMonth()
            val previous = month.minusMonths(1)
            val sessionsDeferred = async { workoutDao.getCompletedSessionsBetween(from, to) }
            val previousCountDeferred = async {
                workoutDao.countCompletedSessionsBetween(previous.atDay(1), previous.atEndOfMonth())
            }
            val setsDeferred = async { workoutDao.countCompletedWorkingSetsBetween(from, to) }
            val volumeDeferred = async { workoutDao.volumeKgBetween(from, to) }
            val sessions = sessionsDeferred.await()
            val durationMinutes = sessions.sumOf { session ->
                val startedAt = session.startedAt
                val finishedAt = session.finishedAt
                if (startedAt != null && finishedAt != null) {
                    Duration.between(startedAt, finishedAt).toMinutes().coerceAtLeast(0).toInt()
                } else {
                    0
                }
            }
            CalendarMonthStats(
                month = month,
                workouts = sessions.size,
                sets = setsDeferred.await(),
                volumeKg = volumeDeferred.await(),
                durationMinutes = durationMinutes,
                workoutsDelta = sessions.size - previousCountDeferred.await(),
            )
        }

    fun muscleLabel(muscleId: String, lang: String): String = taxonomy.muscleLabel(muscleId, lang)

    private fun defaultIncrementForEquipment(equipment: String?): Double = when (equipment) {
        "dumbbell", "kettlebell" -> 2.0
        "body weight", "assisted", "band", "resistance band" -> 0.0
        else -> 2.5
    }

    fun saveProfile(sex: Sex, weightKg: Double) {
        if (weightKg <= 0.0) return
        viewModelScope.launch {
            val now = clock.now()
            val today = clock.today()
            val existing = profileDao.getProfile()
            val updated = (existing ?: UserProfileEntity(
                id = "local",
                displayName = "",
                createdAt = now,
                updatedAt = now,
            )).copy(sex = sex, updatedAt = now)
            profileDao.upsertProfile(updated)
            profileDao.insertBodyWeight(
                BodyWeightLogEntity(
                    id = UUID.randomUUID().toString(),
                    measuredAt = now,
                    localDate = today,
                    weightKg = weightKg,
                ),
            )
            refreshCurrentMode()
        }
    }

    fun refreshSteps() {
        viewModelScope.launch {
            val available = runCatching { healthConnectManager.isAvailable() }.getOrDefault(false)
            val granted = if (available) {
                runCatching { healthConnectManager.hasStepsPermission() }.getOrDefault(false)
            } else {
                false
            }
            if (available && granted && preferences.stepsTrackingEnabled.first()) {
                syncHealthConnectSteps()
            }
        }
    }

    private suspend fun syncHealthConnectSteps() {
        val today = clock.today()
        val from = today.minusDays(29)
        val counts = healthConnectManager.readDailySteps(from, today) ?: return
        val now = clock.now()
        val existingByDate = stepsDao.getDaysBetween(from, today).associateBy { it.localDate }
        val updates = counts.mapNotNull { (date, steps) ->
            if (steps <= 0 || date.isBefore(from) || date.isAfter(today)) return@mapNotNull null
            val existing = existingByDate[date]
            if (existing != null && existing.source == StepSource.HEALTH_CONNECT && existing.steps == steps) {
                null
            } else {
                StepDayEntity(
                    localDate = date,
                    steps = steps,
                    source = StepSource.HEALTH_CONNECT,
                    updatedAt = now,
                )
            }
        }
        if (updates.isNotEmpty()) stepsDao.upsertDays(updates)
    }

    fun setStepGoals(dailyGoal: Int, weeklyGoal: Int) {
        viewModelScope.launch {
            preferences.setStepGoals(dailyGoal, weeklyGoal)
        }
    }

    fun openHistoryDay(date: LocalDate) {
        viewModelScope.launch {
            _state.update { it.copy(historyDayLoading = true) }
            coroutineScope {
                val detailDeferred = async { loadHistoryDay(date) }
                val optionsDeferred = async {
                    runCatching {
                        val plans = planRepository.observePlans().first()
                            .filter { it.archivedAt == null }
                        plans.map { plan ->
                            async {
                                planRepository.getSessions(plan.id).map { session ->
                                    HistorySessionOption(
                                        planSessionId = session.id,
                                        planName = plan.name,
                                        sessionName = session.name,
                                    )
                                }
                            }
                        }.awaitAll().flatten()
                    }.getOrDefault(emptyList())
                }
                val detail = detailDeferred.await()
                val sessionOptions = optionsDeferred.await()
                _state.update {
                    it.copy(
                        historyDay = detail,
                        historyDayLoading = false,
                        historyDayCanRepeat = date == clock.today(),
                        historySessionOptions = sessionOptions,
                        historySessionPickerVisible = false,
                    )
                }
            }
        }
    }

    fun closeHistoryDay() {
        historyPickerSearchJob?.cancel()
        historyPickerSearchJob = null
        _state.update {
            it.copy(
                historyDay = null,
                historyDayLoading = false,
                historyExercisePicker = HistoryExercisePickerState(),
                historySessionPickerVisible = false,
            )
        }
    }

    fun openHistoryExercisePicker() {
        _state.update {
            it.copy(
                historyExercisePicker = HistoryExercisePickerState(
                    visible = true,
                    loading = true,
                ),
            )
        }
        searchHistoryExercisePicker("")
    }

    fun closeHistoryExercisePicker() {
        historyPickerSearchJob?.cancel()
        historyPickerSearchJob = null
        _state.update { it.copy(historyExercisePicker = HistoryExercisePickerState()) }
    }

    fun searchHistoryExercisePicker(query: String) {
        _state.update {
            it.copy(
                historyExercisePicker = it.historyExercisePicker.copy(
                    query = query,
                    loading = true,
                ),
            )
        }
        historyPickerSearchJob?.cancel()
        historyPickerSearchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(180)
            val rows = try {
                withContext(Dispatchers.Default) {
                    workoutRepository.searchExercises(query, contentLang, 60)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            _state.update { current ->
                if (!current.historyExercisePicker.visible) {
                    current
                } else {
                    current.copy(
                        historyExercisePicker = current.historyExercisePicker.copy(
                            rows = rows,
                            loading = false,
                        ),
                    )
                }
            }
        }
    }

    fun openHistorySessionPicker() {
        _state.update { it.copy(historySessionPickerVisible = true) }
    }

    fun closeHistorySessionPicker() {
        _state.update { it.copy(historySessionPickerVisible = false) }
    }

    fun addHistorySession(planSessionId: String) {
        val date = _state.value.historyDay?.date ?: return
        _state.update { it.copy(historySessionPickerVisible = false) }
        viewModelScope.launch {
            val created = workoutRepository.addSessionTemplateForDate(date, planSessionId)
            if (created != null) {
                reloadHistoryDay()
                refreshCurrentMode()
            }
        }
    }

    fun addHistoryLooseExercise(exerciseId: String, sessionName: String) {
        val date = _state.value.historyDay?.date ?: return
        closeHistoryExercisePicker()
        viewModelScope.launch {
            val created = workoutRepository.addLooseExercise(date, exerciseId, sessionName)
            if (created != null) {
                reloadHistoryDay()
                refreshCurrentMode()
            }
        }
    }

    private suspend fun loadHistoryDay(date: LocalDate): DayHistoryDetail = coroutineScope {
        val bodyWeightDeferred = async { profileDao.getLatestWeight()?.weightKg }
        val sessions = workoutRepository.getCompletedSessionsForDate(date)
        val details = sessions.map { session ->
            async { workoutRepository.getSessionDetail(session.id) }
        }.awaitAll().filterNotNull()
        val bodyWeightKg = bodyWeightDeferred.await()
        val exerciseIds = details.flatMap { detail ->
            detail.exercises.map { it.exercise.exerciseId }
        }.distinct()
        val bodyWeightByExercise = if (exerciseIds.isEmpty()) {
            emptyMap()
        } else {
            exerciseDao.getByIds(exerciseIds).associate { exercise ->
                exercise.id to BodyWeightLoad.isBodyWeightExercise(exercise.equipment)
            }
        }
        val daySessions = details.map { detail ->
            val session = detail.session
            val exercises = detail.exercises.map { item ->
                DayHistoryExercise(
                    sessionExerciseId = item.exercise.id,
                    exerciseId = item.exercise.exerciseId,
                    displayName = item.displayName,
                    sets = item.sets,
                    isBodyWeight = bodyWeightByExercise[item.exercise.exerciseId] == true,
                )
            }
            val completedSets = detail.exercises.sumOf { item ->
                item.sets.count { it.log?.completed == true && it.set.setType != SetType.WARMUP }
            }
            val volume = detail.exercises.sumOf { item ->
                val isBodyWeight = bodyWeightByExercise[item.exercise.exerciseId] == true
                item.sets.sumOf { setData ->
                    val log = setData.log
                    if (log?.completed == true && setData.set.setType != SetType.WARMUP) {
                        val left = log.reps ?: 0
                        val right = log.repsRight ?: left
                        val totalReps = if (setData.set.isPerSide) left + right else left
                        BodyWeightLoad.effectiveWeightKg(log.weightKg, bodyWeightKg, isBodyWeight) * totalReps
                    } else {
                        0.0
                    }
                }
            }
            val durationMinutes = if (session.startedAt != null && session.finishedAt != null) {
                Duration.between(session.startedAt, session.finishedAt).toMinutes().coerceAtLeast(0).toInt()
            } else {
                0
            }
            DayHistorySession(
                session = session,
                exercises = exercises,
                volumeKg = volume,
                completedSets = completedSets,
                durationMinutes = durationMinutes,
            )
        }
        DayHistoryDetail(
            date = date,
            sessions = daySessions,
            exerciseCount = daySessions.sumOf { it.exercises.size },
            setsCount = daySessions.sumOf { it.completedSets },
            volumeKg = daySessions.sumOf { it.volumeKg },
            durationMinutes = daySessions.sumOf { it.durationMinutes },
        )
    }

    private suspend fun reloadHistoryDay() {
        val date = _state.value.historyDay?.date ?: return
        val detail = loadHistoryDay(date)
        _state.update {
            it.copy(
                historyDay = detail,
                historyDayLoading = false,
                historyDayCanRepeat = date == clock.today(),
            )
        }
    }

    fun saveHistoryExercise(sessionExerciseId: String, edits: List<HistorySetEdit>, onDone: () -> Unit) {
        viewModelScope.launch {
            edits.forEach { edit ->
                workoutRepository.updateSetType(edit.setId, edit.setType, edit.restSec)
                workoutRepository.logSet(
                    setId = edit.setId,
                    weightKg = edit.weightKg,
                    reps = edit.reps,
                    rir = edit.rir,
                    completed = edit.completed,
                    now = clock.now(),
                    recordPr = false,
                    repsRight = edit.repsRight,
                )
            }
            reloadHistoryDay()
            refreshCurrentMode()
            onDone()
        }
    }

    fun addHistorySet(sessionExerciseId: String) {
        viewModelScope.launch {
            workoutRepository.addExtraSet(sessionExerciseId)
            reloadHistoryDay()
            refreshCurrentMode()
        }
    }

    fun deleteHistorySet(setId: String) {
        viewModelScope.launch {
            workoutRepository.deleteSessionSet(setId)
            reloadHistoryDay()
            refreshCurrentMode()
        }
    }

    fun removeHistoryExercise(sessionExerciseId: String) {
        viewModelScope.launch {
            workoutRepository.removeSessionExercise(sessionExerciseId)
            reloadHistoryDay()
            refreshCurrentMode()
        }
    }

    fun deleteHistorySession(sessionId: String) {
        viewModelScope.launch {
            workoutRepository.deleteCompletedSession(sessionId, clock.now())
            val remaining = _state.value.historyDay?.sessions
                ?.filter { it.session.id != sessionId }
                .orEmpty()
            if (remaining.isEmpty()) {
                _state.update { it.copy(historyDay = null, historyDayLoading = false) }
            } else {
                reloadHistoryDay()
            }
            refreshCurrentMode()
        }
    }

    fun repeatHistorySession(sourceSessionId: String, onStarted: () -> Unit) {
        viewModelScope.launch {
            val id = workoutRepository.startRepeatSession(sourceSessionId, clock.today())
            if (id != null) {
                _state.update { it.copy(historyDay = null, historyDayLoading = false) }
                refreshCurrentMode()
                onStarted()
            }
        }
    }

}
