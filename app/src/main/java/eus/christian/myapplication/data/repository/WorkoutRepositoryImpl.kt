package eus.christian.myapplication.data.repository

import android.content.Context
import androidx.room.withTransaction
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.SessionSetLogRow
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.database.entity.PrRecordEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.data.AchievementEvaluator
import eus.christian.myapplication.domain.engine.BodyWeightLoad
import eus.christian.myapplication.domain.engine.PrCalculator
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.ExerciseChoice
import eus.christian.myapplication.domain.model.LastPerformanceSet
import eus.christian.myapplication.domain.model.SessionVolumeComparison
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionDetail
import eus.christian.myapplication.domain.model.SessionExerciseData
import eus.christian.myapplication.domain.model.SessionSetData
import eus.christian.myapplication.domain.model.SessionStatus
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.repository.WorkoutRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

@Singleton
class WorkoutRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val planDao: PlanDao,
    private val workoutDao: WorkoutDao,
    private val exerciseDao: ExerciseDao,
    private val clock: AppClock,
    private val preferences: AppPreferences,
    @ApplicationContext private val context: Context,
) : WorkoutRepository {
    private val contentLang: String
        get() = contentLanguage(context.resources.configuration.locales[0].language)

    private suspend fun localizedExerciseName(exerciseId: String, fallback: String): String =
        exerciseDao.getLocalizedName(exerciseId, contentLang) ?: fallback

    override suspend fun ensureSchedule(today: LocalDate): List<ScheduledOccurrenceEntity> =
        database.withTransaction {
            val plan = planDao.getActivePlan() ?: return@withTransaction emptyList()
            when (plan.scheduleType) {
                ScheduleType.FIXED_WEEKDAYS -> ensureFixedSchedule(plan, today)
                ScheduleType.CYCLIC_ROTATION -> ensureCyclicSchedule(plan, today)
            }
            workoutDao.getOccurrencesForPlanDate(plan.id, today)
        }

    private suspend fun ensureFixedSchedule(plan: PlanEntity, today: LocalDate) {
        val now = clock.now()
        val start = plan.activeSince ?: today
        if (plan.activeSince == null) {
            planDao.updatePlan(plan.copy(activeSince = today, updatedAt = now))
        }
        val schedule = planDao.getScheduleDays(plan.id).associateBy { it.dayOfWeek }
        val existingByDate = workoutDao.getOccurrencesForPlanBetween(plan.id, start, today)
            .groupBy { it.plannedDate }
        val pendingInserts = mutableListOf<ScheduledOccurrenceEntity>()
        val pendingUpdates = mutableListOf<ScheduledOccurrenceEntity>()
        var date = start
        while (!date.isAfter(today)) {
            val existing = existingByDate[date].orEmpty()
            val day = schedule[date.dayOfWeek.value]
            val stepType = day?.stepType ?: StepType.REST
            if (existing.isEmpty()) {
                val status = when {
                    stepType == StepType.REST -> OccurrenceStatus.REST
                    date.isBefore(today) -> OccurrenceStatus.SKIPPED_UNJUSTIFIED
                    else -> OccurrenceStatus.PLANNED
                }
                pendingInserts.add(
                    ScheduledOccurrenceEntity(
                        id = UUID.randomUUID().toString(),
                        planId = plan.id,
                        planSessionId = if (stepType == StepType.REST) null else day?.planSessionId,
                        stepType = stepType,
                        plannedDate = date,
                        status = status,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } else {
                val desiredSessionId = if (stepType == StepType.REST) null else day?.planSessionId
                existing.forEach { occurrence ->
                    when {
                        date.isBefore(today) && occurrence.status == OccurrenceStatus.PLANNED ->
                            pendingUpdates.add(
                                occurrence.copy(status = OccurrenceStatus.SKIPPED_UNJUSTIFIED, updatedAt = now),
                            )
                        !date.isBefore(today) &&
                            (occurrence.status == OccurrenceStatus.PLANNED || occurrence.status == OccurrenceStatus.REST) -> {
                            val desiredStatus = if (stepType == StepType.REST) OccurrenceStatus.REST else OccurrenceStatus.PLANNED
                            if (occurrence.stepType != stepType ||
                                occurrence.planSessionId != desiredSessionId ||
                                occurrence.status != desiredStatus
                            ) {
                                pendingUpdates.add(
                                    occurrence.copy(
                                        stepType = stepType,
                                        planSessionId = desiredSessionId,
                                        status = desiredStatus,
                                        updatedAt = now,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            date = date.plusDays(1)
        }
        if (pendingUpdates.isNotEmpty()) workoutDao.updateOccurrences(pendingUpdates)
        if (pendingInserts.isNotEmpty()) workoutDao.upsertOccurrences(pendingInserts)
    }

    private suspend fun ensureCyclicSchedule(plan: PlanEntity, today: LocalDate) {
        val now = clock.now()
        val steps = planDao.getCycleSteps(plan.id)
        if (steps.isEmpty()) return
        var state = planDao.getCycleState(plan.id) ?: PlanCycleStateEntity(
            planId = plan.id,
            nextStepIndex = 0,
            nextDate = today,
            startedAt = now,
            updatedAt = now,
        )
        val existingFrom = if (state.nextDate.isBefore(today)) state.nextDate else today
        val existingByDate = workoutDao.getOccurrencesForPlanBetween(plan.id, existingFrom, today)
            .groupBy { it.plannedDate }
            .toMutableMap()
        val pendingInserts = mutableListOf<ScheduledOccurrenceEntity>()
        val pendingUpdates = mutableListOf<ScheduledOccurrenceEntity>()

        while (state.nextDate.isBefore(today)) {
            val index = state.nextStepIndex.coerceIn(0, steps.lastIndex)
            val step = steps[index]
            val date = state.nextDate
            val existing = existingByDate[date].orEmpty()
            if (existing.any { it.status == OccurrenceStatus.IN_PROGRESS }) {
                if (pendingUpdates.isNotEmpty()) workoutDao.updateOccurrences(pendingUpdates)
                if (pendingInserts.isNotEmpty()) workoutDao.upsertOccurrences(pendingInserts)
                planDao.upsertCycleState(state)
                return
            }
            if (step.stepType != StepType.REST) {
                // En rotación la sesión pendiente espera hasta completarse o saltarse;
                // no se marca injustificada al pasar el día.
                val todayExisting = existingByDate[today].orEmpty().toMutableList()
                val oldPlanned = existing.filter { it.status == OccurrenceStatus.PLANNED }
                if (todayExisting.isEmpty() && oldPlanned.isNotEmpty()) {
                    val moved = oldPlanned.last().copy(plannedDate = today, updatedAt = now)
                    pendingUpdates.add(moved)
                    todayExisting.add(moved)
                    existingByDate[today] = todayExisting
                    oldPlanned.dropLast(1).forEach {
                        pendingUpdates.add(it.copy(status = OccurrenceStatus.RESCHEDULED, updatedAt = now))
                    }
                } else {
                    oldPlanned.forEach {
                        pendingUpdates.add(it.copy(status = OccurrenceStatus.RESCHEDULED, updatedAt = now))
                    }
                }
                state = state.copy(nextDate = today, updatedAt = now)
                break
            }
            if (existing.isEmpty()) {
                pendingInserts.add(
                    ScheduledOccurrenceEntity(
                        id = UUID.randomUUID().toString(),
                        planId = plan.id,
                        planSessionId = null,
                        stepType = StepType.REST,
                        plannedDate = date,
                        status = OccurrenceStatus.REST,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } else {
                existing.forEach { occurrence ->
                    if (occurrence.status == OccurrenceStatus.PLANNED) {
                        pendingUpdates.add(occurrence.copy(status = OccurrenceStatus.REST, updatedAt = now))
                    }
                }
            }
            state = state.copy(
                nextStepIndex = (index + 1) % steps.size,
                nextDate = date.plusDays(1),
                updatedAt = now,
            )
        }

        if (!state.nextDate.isAfter(today)) {
            val index = state.nextStepIndex.coerceIn(0, steps.lastIndex)
            val step = steps[index]
            val existing = existingByDate[today].orEmpty()
            if (existing.isEmpty()) {
                val status = if (step.stepType == StepType.REST) OccurrenceStatus.REST else OccurrenceStatus.PLANNED
                pendingInserts.add(
                    ScheduledOccurrenceEntity(
                        id = UUID.randomUUID().toString(),
                        planId = plan.id,
                        planSessionId = if (step.stepType == StepType.REST) null else step.planSessionId,
                        stepType = step.stepType,
                        plannedDate = today,
                        status = status,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } else if (step.stepType == StepType.REST) {
                existing.filter { it.status == OccurrenceStatus.PLANNED }.forEach {
                    pendingUpdates.add(it.copy(status = OccurrenceStatus.REST, updatedAt = now))
                }
            }
        }
        if (pendingUpdates.isNotEmpty()) workoutDao.updateOccurrences(pendingUpdates)
        if (pendingInserts.isNotEmpty()) workoutDao.upsertOccurrences(pendingInserts)
        planDao.upsertCycleState(state)
    }

    override suspend fun getTodayOccurrences(today: LocalDate): List<ScheduledOccurrenceEntity> {
        val activeId = planDao.getActivePlan()?.id ?: return emptyList()
        return workoutDao.getOccurrencesForPlanDate(activeId, today)
    }

    override suspend fun getOccurrencesForPlan(planId: String): List<ScheduledOccurrenceEntity> =
        workoutDao.getOccurrencesForPlan(planId)

    override suspend fun getOccurrencesForPlanBetween(
        planId: String,
        from: LocalDate,
        to: LocalDate,
    ): List<ScheduledOccurrenceEntity> =
        workoutDao.getOccurrencesForPlanBetween(planId, from, to)

    override suspend fun startOrResumeSession(occurrenceId: String, today: LocalDate): String? =
        database.withTransaction {
            val occurrence = workoutDao.getOccurrence(occurrenceId) ?: return@withTransaction null
            if (occurrence.stepType == StepType.REST) return@withTransaction null
            workoutDao.getSessionForOccurrence(occurrenceId)?.let { return@withTransaction it.id }
            val planSessionId = occurrence.planSessionId ?: return@withTransaction null
            val planSession = planDao.getSession(planSessionId) ?: return@withTransaction null
            createSessionForOccurrence(occurrence, planSession, today, clock.now())
        }

    private suspend fun createSessionForOccurrence(
        occurrence: ScheduledOccurrenceEntity,
        planSession: eus.christian.myapplication.core.database.entity.PlanSessionEntity,
        today: LocalDate,
        now: Instant,
    ): String {
        val planSessionId = planSession.id
        val sessionId = UUID.randomUUID().toString()
        workoutDao.upsertSession(
            WorkoutSessionEntity(
                id = sessionId,
                occurrenceId = occurrence.id,
                planId = occurrence.planId,
                planSessionId = planSessionId,
                sessionName = planSession.name,
                startedAt = now,
                status = SessionStatus.IN_PROGRESS,
                localDate = today,
                createdAt = now,
                updatedAt = now,
            ),
        )
        if (occurrence.status == OccurrenceStatus.PLANNED) {
            workoutDao.updateOccurrence(occurrence.copy(status = OccurrenceStatus.IN_PROGRESS, updatedAt = now))
        }
        val planExercises = planDao.getExercises(planSessionId)
        val exerciseIds = planExercises.map { it.exerciseId }.distinct()
        val planSetsByExercise: Map<String, List<eus.christian.myapplication.core.database.entity.PlanSetEntity>>
        val exercisesById: Map<String, eus.christian.myapplication.core.database.entity.ExerciseEntity>
        val translationsByExercise: Map<String, List<eus.christian.myapplication.core.database.entity.ExerciseTranslationEntity>>
        coroutineScope {
            val setsDeferred = async {
                if (planExercises.isEmpty()) {
                    emptyMap()
                } else {
                    planDao.getSetsForExercises(planExercises.map { it.id }).groupBy { it.planExerciseId }
                }
            }
            val exercisesDeferred = async {
                if (exerciseIds.isEmpty()) emptyMap() else exerciseDao.getByIds(exerciseIds).associateBy { it.id }
            }
            val translationsDeferred = async {
                if (exerciseIds.isEmpty()) {
                    emptyMap()
                } else {
                    exerciseDao.getTranslationsFor(exerciseIds).groupBy { it.exerciseId }
                }
            }
            planSetsByExercise = setsDeferred.await()
            exercisesById = exercisesDeferred.await()
            translationsByExercise = translationsDeferred.await()
         }
        val restOverrides = preferences.exerciseRestOverrides.first()
        val defaultTargetRir = preferences.defaultTargetRir.first()
        val rirOverrides = preferences.exerciseRirOverrides.first()
        val sessionExercises = planExercises.mapIndexed { index, planExercise ->
            val exercise = exercisesById[planExercise.exerciseId]
            val translations = translationsByExercise[planExercise.exerciseId].orEmpty()
            val snapshotName = translations.firstOrNull { it.lang == contentLang }?.name
                ?: translations.firstOrNull { it.lang == "es" }?.name
                ?: exercise?.nameOriginal
                ?: planExercise.exerciseId
            SessionExerciseEntity(
                id = UUID.randomUUID().toString(),
                workoutSessionId = sessionId,
                exerciseId = planExercise.exerciseId,
                nameSnapshot = snapshotName,
                orderIndex = index,
                restSec = restOverrides[planExercise.exerciseId] ?: planExercise.restSec,
            )
        }
        if (sessionExercises.isNotEmpty()) {
            workoutDao.upsertSessionExercises(sessionExercises)
        }
        val sessionSets = planExercises.flatMapIndexed { index, planExercise ->
            val sessionExerciseId = sessionExercises[index].id
            val fallbackRir = rirOverrides[planExercise.exerciseId] ?: defaultTargetRir
            val planSets = planSetsByExercise[planExercise.id].orEmpty().ifEmpty {
                listOf(
                    eus.christian.myapplication.core.database.entity.PlanSetEntity(
                        id = "virtual-${planExercise.id}",
                        planExerciseId = planExercise.id,
                        setIndex = 0,
                        repMin = 8,
                        repMax = 12,
                    ),
                )
            }
            planSets.map { planSet ->
                SessionSetEntity(
                    id = UUID.randomUUID().toString(),
                    sessionExerciseId = sessionExerciseId,
                    setIndex = planSet.setIndex,
                    repMin = planSet.repMin,
                    repMax = planSet.repMax,
                    targetWeightKg = planSet.targetWeightKg,
                    targetRir = planSet.targetRir ?: planExercise.targetRir ?: fallbackRir,
                    isWarmup = planSet.isWarmup,
                    isExtraAdded = false,
                    isPerSide = planSet.isPerSide,
                    setType = if (planSet.isWarmup) SetType.WARMUP else SetType.EFFECTIVE,
                )
            }
        }
        if (sessionSets.isNotEmpty()) {
            workoutDao.upsertSessionSets(sessionSets)
        }
        return sessionId
    }

    override suspend fun startRepeatSession(sourceSessionId: String, today: LocalDate): String? =
        database.withTransaction {
            val source = workoutDao.getSessionById(sourceSessionId) ?: return@withTransaction null
            if (source.status != SessionStatus.COMPLETED && source.status != SessionStatus.DISCARDED) {
                return@withTransaction source.id
            }
            val now = clock.now()
            val defaultTargetRir = preferences.defaultTargetRir.first()
            val rirOverrides = preferences.exerciseRirOverrides.first()
            val planSession = source.planSessionId?.let { planDao.getSession(it) }
            if (planSession != null) {
                val planId = source.planId ?: planDao.getActivePlan()?.id ?: planSession.planId
                val occurrenceId = UUID.randomUUID().toString()
                val occurrence = ScheduledOccurrenceEntity(
                    id = occurrenceId,
                    planId = planId,
                    planSessionId = planSession.id,
                    stepType = if (planSession.type == SessionType.CARDIO) StepType.CARDIO else StepType.WORKOUT,
                    plannedDate = today,
                    status = OccurrenceStatus.IN_PROGRESS,
                    createdAt = now,
                    updatedAt = now,
                )
                workoutDao.upsertOccurrence(occurrence)
                createSessionForOccurrence(occurrence, planSession, today, now)
            } else {
                val newId = UUID.randomUUID().toString()
                workoutDao.upsertSession(
                    source.copy(
                        id = newId,
                        occurrenceId = null,
                        startedAt = now,
                        finishedAt = null,
                        status = SessionStatus.IN_PROGRESS,
                        isLight = false,
                        localDate = today,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                val sourceExercises = workoutDao.getSessionExercises(source.id)
                val newExercises = sourceExercises.mapIndexed { index, sourceExercise ->
                    sourceExercise.copy(
                        id = UUID.randomUUID().toString(),
                        workoutSessionId = newId,
                        orderIndex = index,
                    )
                }
                if (newExercises.isNotEmpty()) {
                    workoutDao.upsertSessionExercises(newExercises)
                }
                val setsByExercise = workoutDao.getSessionSetsForSession(source.id)
                    .groupBy { it.sessionExerciseId }
                val newSets = sourceExercises.zip(newExercises).flatMap { (sourceExercise, newExercise) ->
                    setsByExercise[sourceExercise.id].orEmpty().map { sourceSet ->
                        sourceSet.copy(
                            id = UUID.randomUUID().toString(),
                            sessionExerciseId = newExercise.id,
                            targetRir = sourceSet.targetRir
                                ?: rirOverrides[sourceExercise.exerciseId]
                                ?: defaultTargetRir,
                        )
                    }
                }
                if (newSets.isNotEmpty()) {
                    workoutDao.upsertSessionSets(newSets)
                }
                newId
            }
        }

    override suspend fun getCompletedSessionsForDate(date: LocalDate): List<WorkoutSessionEntity> =
        workoutDao.getCompletedSessionsForDate(date)

    override suspend fun addLooseExercise(
        date: LocalDate,
        exerciseId: String,
        sessionName: String,
    ): String? = database.withTransaction {
        val today = clock.today()
        if (date.isAfter(today)) return@withTransaction null
        val exercise = exerciseDao.getById(exerciseId) ?: return@withTransaction null
        val now = clock.now()
        val effectiveTargetRir = preferences.effectiveTargetRir(exerciseId)
        val completedAt = if (date == today) {
            now
        } else {
            date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        }
        val session = workoutDao.getLooseSessionForDate(date) ?: WorkoutSessionEntity(
            id = UUID.randomUUID().toString(),
            occurrenceId = null,
            planId = null,
            planSessionId = null,
            sessionName = sessionName,
            startedAt = null,
            finishedAt = null,
            status = SessionStatus.COMPLETED,
            isLight = false,
            notes = null,
            localDate = date,
            createdAt = now,
            updatedAt = now,
        ).also { workoutDao.upsertSession(it) }
        val existingExercises = workoutDao.getSessionExercises(session.id)
        val existingExercise = existingExercises.firstOrNull { it.exerciseId == exerciseId }
        val sessionExerciseId = existingExercise?.id ?: UUID.randomUUID().toString()
        if (existingExercise == null) {
            val orderIndex = (existingExercises.maxOfOrNull { it.orderIndex } ?: -1) + 1
            workoutDao.upsertSessionExercises(
                listOf(
                    SessionExerciseEntity(
                        id = sessionExerciseId,
                        workoutSessionId = session.id,
                        exerciseId = exerciseId,
                        nameSnapshot = localizedExerciseName(exerciseId, exercise.nameOriginal),
                        orderIndex = orderIndex,
                        restSec = preferences.effectiveRestSec(exerciseId),
                    ),
                ),
            )
        }
        val existingSets = workoutDao.getSessionSets(sessionExerciseId)
        val lastSet = existingSets.lastOrNull()
        val setId = UUID.randomUUID().toString()
        workoutDao.upsertSessionSets(
            listOf(
                SessionSetEntity(
                    id = setId,
                    sessionExerciseId = sessionExerciseId,
                    setIndex = (existingSets.maxOfOrNull { it.setIndex } ?: -1) + 1,
                    repMin = lastSet?.repMin ?: 8,
                    repMax = lastSet?.repMax ?: 12,
                    targetWeightKg = lastSet?.targetWeightKg,
                    targetRir = lastSet?.targetRir ?: effectiveTargetRir,
                    isWarmup = false,
                    isExtraAdded = true,
                    isPerSide = lastSet?.isPerSide ?: false,
                    setType = SetType.EFFECTIVE,
                    restSec = null,
                ),
            ),
        )
        workoutDao.upsertSetLogs(
            listOf(
                SetLogEntity(
                    id = UUID.randomUUID().toString(),
                    sessionSetId = setId,
                    weightKg = 0.0,
                    reps = 12,
                    rir = effectiveTargetRir,
                    completed = true,
                    completedAt = completedAt,
                    notes = null,
                    repsRight = null,
                ),
            ),
        )
        sessionExerciseId
    }

    override suspend fun addSessionTemplateForDate(date: LocalDate, planSessionId: String): String? =
        database.withTransaction {
            if (date.isAfter(clock.today())) return@withTransaction null
            val planSession = planDao.getSession(planSessionId) ?: return@withTransaction null
            val now = clock.now()
            val sessionId = UUID.randomUUID().toString()
            workoutDao.upsertSession(
                WorkoutSessionEntity(
                    id = sessionId,
                    occurrenceId = null,
                    planId = planSession.planId,
                    planSessionId = planSession.id,
                    sessionName = planSession.name,
                    startedAt = null,
                    finishedAt = null,
                    status = SessionStatus.COMPLETED,
                    isLight = false,
                    notes = null,
                    localDate = date,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            val restOverrides = preferences.exerciseRestOverrides.first()
            val defaultTargetRir = preferences.defaultTargetRir.first()
            val rirOverrides = preferences.exerciseRirOverrides.first()
            val planExercises = planDao.getExercises(planSessionId)
            val exerciseIds = planExercises.map { it.exerciseId }.distinct()
            val planSetsByExercise: Map<String, List<eus.christian.myapplication.core.database.entity.PlanSetEntity>>
            val exercisesById: Map<String, eus.christian.myapplication.core.database.entity.ExerciseEntity>
            val translationsByExercise: Map<String, List<eus.christian.myapplication.core.database.entity.ExerciseTranslationEntity>>
            coroutineScope {
                val setsDeferred = async {
                    if (planExercises.isEmpty()) {
                        emptyMap()
                    } else {
                        planDao.getSetsForExercises(planExercises.map { it.id }).groupBy { it.planExerciseId }
                    }
                }
                val exercisesDeferred = async {
                    if (exerciseIds.isEmpty()) emptyMap() else exerciseDao.getByIds(exerciseIds).associateBy { it.id }
                }
                val translationsDeferred = async {
                    if (exerciseIds.isEmpty()) {
                        emptyMap()
                    } else {
                        exerciseDao.getTranslationsFor(exerciseIds).groupBy { it.exerciseId }
                    }
                }
                planSetsByExercise = setsDeferred.await()
                exercisesById = exercisesDeferred.await()
                translationsByExercise = translationsDeferred.await()
             }
            val sessionExercises = planExercises.mapIndexed { index, planExercise ->
                val exercise = exercisesById[planExercise.exerciseId]
                val translations = translationsByExercise[planExercise.exerciseId].orEmpty()
                val snapshotName = translations.firstOrNull { it.lang == contentLang }?.name
                    ?: translations.firstOrNull { it.lang == "es" }?.name
                    ?: exercise?.nameOriginal
                    ?: planExercise.exerciseId
                SessionExerciseEntity(
                    id = UUID.randomUUID().toString(),
                    workoutSessionId = sessionId,
                    exerciseId = planExercise.exerciseId,
                    nameSnapshot = snapshotName,
                    orderIndex = index,
                    restSec = restOverrides[planExercise.exerciseId] ?: planExercise.restSec,
                    notes = null,
                )
            }
            if (sessionExercises.isNotEmpty()) {
                workoutDao.upsertSessionExercises(sessionExercises)
            }
            val sessionSets = planExercises.flatMapIndexed { index, planExercise ->
                val sessionExerciseId = sessionExercises[index].id
                val fallbackRir = rirOverrides[planExercise.exerciseId] ?: defaultTargetRir
                planSetsByExercise[planExercise.id].orEmpty().map { planSet ->
                    SessionSetEntity(
                        id = UUID.randomUUID().toString(),
                        sessionExerciseId = sessionExerciseId,
                        setIndex = planSet.setIndex,
                        repMin = planSet.repMin,
                        repMax = planSet.repMax,
                        targetWeightKg = planSet.targetWeightKg,
                        targetRir = planSet.targetRir ?: planExercise.targetRir ?: fallbackRir,
                        isWarmup = planSet.isWarmup,
                        isExtraAdded = false,
                        isPerSide = planSet.isPerSide,
                        setType = SetType.EFFECTIVE,
                        restSec = null,
                    )
                }
            }
            if (sessionSets.isNotEmpty()) {
                workoutDao.upsertSessionSets(sessionSets)
            }
            sessionId
        }

    override suspend fun getActiveSession(): WorkoutSessionEntity? =
        workoutDao.getLatestSessionWithStatus(SessionStatus.IN_PROGRESS)

    override suspend fun getSessionDetail(sessionId: String): SessionDetail? {
        val session = workoutDao.getSessionById(sessionId) ?: return null
        return coroutineScope {
            val exercisesDeferred = async { workoutDao.getSessionExercises(sessionId) }
            val rowsDeferred = async { workoutDao.getSessionSetLogs(sessionId) }
            val cardioDeferred = async { workoutDao.getCardioForSession(sessionId) }
            val sessionExercises = exercisesDeferred.await()
            val rowsByExercise = rowsDeferred.await().groupBy { it.sessionExerciseId }
            val exerciseIds = sessionExercises.map { it.exerciseId }.distinct()
            val translationsByExercise = if (exerciseIds.isEmpty()) {
                emptyMap()
            } else {
                exerciseDao.getTranslationsFor(exerciseIds).groupBy { it.exerciseId }
            }
            val exercises = sessionExercises.map { sessionExercise ->
                val sets = rowsByExercise[sessionExercise.id].orEmpty().map { it.toSessionSetData() }
                val translations = translationsByExercise[sessionExercise.exerciseId].orEmpty()
                val exerciseName = translations.firstOrNull { it.lang == contentLang }?.name
                    ?: translations.firstOrNull { it.lang == "es" }?.name
                    ?: sessionExercise.nameSnapshot
                SessionExerciseData(exercise = sessionExercise, displayName = exerciseName, sets = sets)
            }
            SessionDetail(
                session = session,
                exercises = exercises,
                cardioLogs = cardioDeferred.await(),
            )
        }
    }

    private fun SessionSetLogRow.toSessionSetData(): SessionSetData {
        val set = SessionSetEntity(
            id = setId,
            sessionExerciseId = sessionExerciseId,
            setIndex = setIndex,
            repMin = repMin,
            repMax = repMax,
            targetWeightKg = targetWeightKg,
            targetRir = targetRir,
            isWarmup = isWarmup,
            isExtraAdded = isExtraAdded,
            isPerSide = isPerSide,
            setType = setType,
            restSec = restSec,
        )
        val log = logId?.let { id ->
            SetLogEntity(
                id = id,
                sessionSetId = setId,
                weightKg = logWeightKg,
                reps = logReps,
                rir = logRir,
                completed = logCompleted ?: false,
                completedAt = logCompletedAt,
                notes = logNotes,
                repsRight = logRepsRight,
            )
        }
        return SessionSetData(set = set, log = log)
    }

    override suspend fun logSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        completed: Boolean,
        now: Instant,
        notes: String?,
        recordPr: Boolean,
        repsRight: Int?,
    ) {
        database.withTransaction {
            val existing = workoutDao.getSetLog(setId)
            val updated = (existing ?: SetLogEntity(id = UUID.randomUUID().toString(), sessionSetId = setId)).copy(
                weightKg = weightKg,
                reps = reps,
                rir = rir,
                completed = completed,
                completedAt = if (completed) (existing?.completedAt ?: now) else null,
                notes = if (notes != null) notes.trim().takeIf { it.isNotEmpty() } else existing?.notes,
                repsRight = repsRight,
            )
            if (existing != null) {
                workoutDao.updateSetLog(updated)
            } else {
                workoutDao.upsertSetLogs(listOf(updated))
            }
            if (!completed || recordPr) {
                database.progressDao().deletePrRecordsForSetLog(updated.id)
            }
            if (completed && recordPr) {
                recordPrIfNeeded(setId, updated)
            }
        }
    }

    override suspend fun updateSetType(setId: String, setType: SetType, restSec: Int?) {
        val set = workoutDao.getSessionSet(setId) ?: return
        workoutDao.updateSessionSet(
            setId = setId,
            repMin = set.repMin,
            repMax = set.repMax,
            targetWeightKg = set.targetWeightKg,
            targetRir = set.targetRir,
            isWarmup = setType == SetType.WARMUP,
            setType = setType.name,
            restSec = restSec,
        )
    }

    override suspend fun updateSetNotes(setId: String, notes: String?) {
        val existing = workoutDao.getSetLog(setId)
        val normalized = notes?.trim()?.takeIf { it.isNotEmpty() }
        val updated = (existing ?: SetLogEntity(
            id = UUID.randomUUID().toString(),
            sessionSetId = setId,
            completed = false,
        )).copy(notes = normalized)
        if (existing != null) {
            workoutDao.updateSetLog(updated)
        } else {
            workoutDao.upsertSetLogs(listOf(updated))
        }
    }

    override suspend fun updateExerciseRest(sessionExerciseId: String, restSec: Int) {
        val current = workoutDao.getSessionExercise(sessionExerciseId) ?: return
        workoutDao.updateSessionExercises(
            listOf(current.copy(restSec = restSec.coerceIn(0, 1800))),
        )
    }

    override suspend fun updateExerciseOrder(sessionId: String, orderedExerciseIds: List<String>) {
        val current = workoutDao.getSessionExercises(sessionId)
        val byId = current.associateBy { it.id }
        val reordered = orderedExerciseIds.mapIndexedNotNull { index, id ->
            byId[id]?.copy(orderIndex = index)
        }
        if (reordered.isNotEmpty()) {
            val missing = current.filter { it.id !in orderedExerciseIds }
                .mapIndexed { i, item -> item.copy(orderIndex = reordered.size + i) }
            workoutDao.updateSessionExercises(reordered + missing)
        }
    }

    override suspend fun addExerciseToSession(sessionId: String, exerciseId: String): String? =
        database.withTransaction {
            val exercise = exerciseDao.getById(exerciseId) ?: return@withTransaction null
            val session = workoutDao.getSessionById(sessionId) ?: return@withTransaction null
            val effectiveTargetRir = preferences.effectiveTargetRir(exerciseId)
            val existing = workoutDao.getSessionExercises(sessionId)
            val name = localizedExerciseName(exerciseId, exercise.nameOriginal)
            val id = UUID.randomUUID().toString()
            workoutDao.upsertSessionExercises(
                listOf(
                    SessionExerciseEntity(
                        id = id,
                        workoutSessionId = sessionId,
                        exerciseId = exerciseId,
                        nameSnapshot = name,
                        orderIndex = (existing.maxOfOrNull { it.orderIndex } ?: -1) + 1,
                        restSec = preferences.effectiveRestSec(exerciseId),
                        notes = null,
                    ),
                ),
            )
            val sets = (0 until 3).map { index ->
                SessionSetEntity(
                    id = UUID.randomUUID().toString(),
                    sessionExerciseId = id,
                    setIndex = index,
                    repMin = 8,
                    repMax = 12,
                    targetRir = effectiveTargetRir,
                )
            }
            workoutDao.upsertSessionSets(sets)
            session.id
            id
        }

    override suspend fun removeSessionExercise(sessionExerciseId: String) {
        database.withTransaction {
            val exercise = workoutDao.getSessionExercise(sessionExerciseId)
            database.progressDao().deletePrRecordsForSessionExercise(sessionExerciseId)
            workoutDao.deleteSessionExercise(sessionExerciseId)
            val session = exercise?.let { workoutDao.getSessionById(it.workoutSessionId) }
            if (session != null && session.isLooseSession() && workoutDao.getSessionExercises(session.id).isEmpty()) {
                database.progressDao().deletePrRecordsForSession(session.id)
                workoutDao.deleteSession(session.id)
            }
        }
    }

    private fun WorkoutSessionEntity.isLooseSession(): Boolean =
        occurrenceId == null && planId == null && planSessionId == null

    override suspend fun swapSessionExercise(sessionExerciseId: String, newExerciseId: String): Boolean =
        database.withTransaction {
            val current = workoutDao.getSessionExercise(sessionExerciseId) ?: return@withTransaction false
            val exercise = exerciseDao.getById(newExerciseId) ?: return@withTransaction false
            val name = localizedExerciseName(newExerciseId, exercise.nameOriginal)
            database.progressDao().deletePrRecordsForSessionExercise(sessionExerciseId)
            workoutDao.deleteSetLogsForExercise(sessionExerciseId)
            workoutDao.updateSessionExercises(
                listOf(current.copy(exerciseId = newExerciseId, nameSnapshot = name)),
            )
            true
        }

    override suspend fun setSessionLight(sessionId: String, isLight: Boolean, now: Instant) {
        val session = workoutDao.getSessionById(sessionId) ?: return
        workoutDao.updateSession(session.copy(isLight = isLight, updatedAt = now))
    }

    override suspend fun searchExercises(query: String, lang: String, limit: Int): List<ExerciseChoice> {
        val normalized = TextNormalizer.normalize(query)
        val rows = if (normalized.isBlank()) {
            exerciseDao.getDisplayPage(lang = lang, limit = limit, offset = 0)
        } else {
            exerciseDao.search(query = normalized, lang = lang, limit = limit)
        }
        return rows.map { row ->
            ExerciseChoice(
                id = row.exercise.id,
                name = row.displayName ?: row.exercise.nameOriginal,
                imageAsset = row.exercise.imageAsset,
                gifAsset = row.exercise.gifAsset,
                target = row.exercise.target,
                primaryMuscleId = row.primaryMuscleId,
                equipment = row.exercise.equipment,
            )
        }
    }

    override suspend fun getExerciseChoice(exerciseId: String, lang: String): ExerciseChoice? {
        val exercise = exerciseDao.getById(exerciseId) ?: return null
        return coroutineScope {
            val translationsDeferred = async { exerciseDao.getTranslations(exerciseId) }
            val musclesDeferred = async { exerciseDao.getMuscles(exerciseId) }
            val translations = translationsDeferred.await()
            val name = translations.firstOrNull { it.lang == lang }?.name
                ?: translations.firstOrNull { it.lang == "es" }?.name
                ?: exercise.nameOriginal
            val primary = musclesDeferred.await()
                .firstOrNull { it.role == eus.christian.myapplication.domain.model.ExerciseRole.PRIMARY }
                ?.muscleId
            ExerciseChoice(
                id = exercise.id,
                name = name,
                imageAsset = exercise.imageAsset,
                gifAsset = exercise.gifAsset,
                target = exercise.target,
                primaryMuscleId = primary,
                equipment = exercise.equipment,
            )
        }
    }

    override suspend fun getLastExercisePerformance(exerciseId: String): List<LastPerformanceSet> {
        val rows = workoutDao.getRecentCompletedSetsForExercise(exerciseId)
        val lastSessionId = rows.firstOrNull()?.sessionId ?: return emptyList()
        return rows.filter { it.sessionId == lastSessionId }
            .filter { !it.isWarmup }
            .asReversed()
            .map {
                LastPerformanceSet(
                    weightKg = it.weightKg,
                    reps = it.reps,
                    rir = it.rir,
                    repsRight = it.repsRight,
                )
            }
    }

    override suspend fun getSessionVolumeComparison(sessionId: String): SessionVolumeComparison =
        coroutineScope {
            val session = workoutDao.getSessionById(sessionId)
            val currentDeferred = async { workoutDao.volumeKgForSession(sessionId) }
            val previousDeferred = async {
                val planSessionId = session?.planSessionId
                if (planSessionId != null) {
                    workoutDao.getPreviousCompletedSession(planSessionId, sessionId)
                } else {
                    null
                }
            }
            val previous = previousDeferred.await()
            SessionVolumeComparison(
                currentKg = currentDeferred.await(),
                previousKg = previous?.let { workoutDao.volumeKgForSession(it.id) },
                previousDate = previous?.localDate,
            )
        }

    private suspend fun recordPrIfNeeded(setId: String, log: SetLogEntity) {
        val set = workoutDao.getSessionSet(setId) ?: return
        if (set.isWarmup) return
        val sessionExercise = workoutDao.getSessionExercise(set.sessionExerciseId) ?: return
        val exerciseId = sessionExercise.exerciseId
        val rawReps = log.reps ?: return
        val reps = if (set.isPerSide) minOf(rawReps, log.repsRight ?: rawReps) else rawReps
        val exercise = exerciseDao.getById(exerciseId)
        if (exercise?.isStretch == true) return
        val isBodyWeight = BodyWeightLoad.isBodyWeightExercise(exercise?.equipment)
        if (!isBodyWeight && log.weightKg == null) return
        val bodyWeightKg = if (isBodyWeight) {
            database.profileDao().getLatestWeight()?.weightKg
        } else {
            null
        }
        val weight = BodyWeightLoad.effectiveWeightKg(log.weightKg, bodyWeightKg, isBodyWeight)
        if (weight <= 0.0 || reps <= 0) return
        val progressDao = database.progressDao()
        val existingPrs = progressDao.getPrsForExercise(exerciseId)
        val localDate = clock.today()

        val maxWeight = existingPrs.filter { it.type == PrType.MAX_WEIGHT }.maxOfOrNull { it.value } ?: 0.0
        if (weight > maxWeight) {
            progressDao.insertPr(
                PrRecordEntity(
                    id = UUID.randomUUID().toString(),
                    exerciseId = exerciseId,
                    type = PrType.MAX_WEIGHT,
                    value = weight,
                    weightKg = weight,
                    reps = reps,
                    rir = log.rir,
                    estimated = false,
                    achievedAt = log.completedAt ?: clock.now(),
                    localDate = localDate,
                    workoutSessionId = sessionExercise.workoutSessionId,
                    setLogId = log.id,
                ),
            )
        }

        val e1rm = PrCalculator.estimatedOneRepMax(weight, reps, log.rir)
        if (e1rm != null) {
            val maxE1rm = existingPrs.filter { it.type == PrType.MAX_E1RM }.maxOfOrNull { it.value } ?: 0.0
            if (e1rm > maxE1rm) {
                progressDao.insertPr(
                    PrRecordEntity(
                        id = UUID.randomUUID().toString(),
                        exerciseId = exerciseId,
                        type = PrType.MAX_E1RM,
                        value = e1rm,
                        weightKg = weight,
                        reps = reps,
                        rir = log.rir,
                        estimated = true,
                        achievedAt = log.completedAt ?: clock.now(),
                        localDate = localDate,
                        workoutSessionId = sessionExercise.workoutSessionId,
                        setLogId = log.id,
                    ),
                )
            }
        }

    }

    override suspend fun addExtraSet(sessionExerciseId: String): String? {
        val sets = workoutDao.getSessionSets(sessionExerciseId)
        val last = sets.lastOrNull() ?: return null
        val exerciseId = workoutDao.getSessionExercise(sessionExerciseId)?.exerciseId
        val fallbackRir = if (exerciseId != null) {
            preferences.effectiveTargetRir(exerciseId)
        } else {
            preferences.defaultTargetRir.first()
        }
        val id = UUID.randomUUID().toString()
        workoutDao.upsertSessionSets(
            listOf(
                SessionSetEntity(
                    id = id,
                    sessionExerciseId = sessionExerciseId,
                    setIndex = (sets.maxOfOrNull { it.setIndex } ?: -1) + 1,
                    repMin = last.repMin,
                    repMax = last.repMax,
                    targetWeightKg = last.targetWeightKg,
                    targetRir = last.targetRir ?: fallbackRir,
                    isWarmup = false,
                    isExtraAdded = true,
                    isPerSide = last.isPerSide,
                ),
            ),
        )
        return id
    }

    override suspend fun deleteSessionSet(setId: String) {
        database.withTransaction {
            database.progressDao().deletePrRecordsForSessionSet(setId)
            workoutDao.deleteSessionSet(setId)
        }
    }

    override suspend fun finishSession(sessionId: String, today: LocalDate, now: Instant) {
        database.withTransaction {
            val session = workoutDao.getSessionById(sessionId) ?: return@withTransaction
            val updatedSession = session.copy(
                status = SessionStatus.COMPLETED,
                finishedAt = now,
                updatedAt = now,
            )
            workoutDao.updateSession(updatedSession)
            val occurrence = session.occurrenceId?.let { workoutDao.getOccurrence(it) }
            if (occurrence != null) {
                workoutDao.updateOccurrence(occurrence.copy(status = OccurrenceStatus.COMPLETED, updatedAt = now))
                advanceCyclicAfter(occurrence, today, now)
            }
        }
        AchievementEvaluator.evaluate(database, now, today)
    }

    override suspend fun deleteCompletedSession(sessionId: String, now: Instant) {
        database.withTransaction {
            val session = workoutDao.getSessionById(sessionId) ?: return@withTransaction
            if (session.status != SessionStatus.COMPLETED) return@withTransaction
            val occurrence = session.occurrenceId?.let { workoutDao.getOccurrence(it) }
            database.progressDao().deletePrRecordsForSession(sessionId)
            workoutDao.deleteSession(sessionId)
            if (occurrence != null && occurrence.status == OccurrenceStatus.COMPLETED) {
                val reset = occurrence.copy(status = OccurrenceStatus.PLANNED, updatedAt = now)
                workoutDao.updateOccurrence(reset)
                restoreCyclicStateForDeletedTodaySession(reset, now)
            }
        }
    }

    private suspend fun restoreCyclicStateForDeletedTodaySession(
        occurrence: ScheduledOccurrenceEntity,
        now: Instant,
    ) {
        val today = clock.today()
        if (occurrence.plannedDate != today) return
        val plan = planDao.getPlan(occurrence.planId) ?: return
        if (plan.scheduleType != ScheduleType.CYCLIC_ROTATION) return
        val state = planDao.getCycleState(occurrence.planId) ?: return
        if (state.nextDate != today.plusDays(1)) return
        val steps = planDao.getCycleSteps(occurrence.planId)
        if (steps.isEmpty()) return
        val stepIndex = steps.indexOfFirst { step ->
            step.stepType == occurrence.stepType && step.planSessionId == occurrence.planSessionId
        }
        if (stepIndex < 0) return
        planDao.upsertCycleState(
            state.copy(nextStepIndex = stepIndex, nextDate = today, updatedAt = now),
        )
    }

    override suspend fun discardSession(sessionId: String, occurrenceId: String?, now: Instant) {
        database.withTransaction {
            database.progressDao().deletePrRecordsForSession(sessionId)
            workoutDao.deleteSession(sessionId)
            if (occurrenceId != null) {
                val occurrence = workoutDao.getOccurrence(occurrenceId) ?: return@withTransaction
                val status = if (occurrence.plannedDate.isBefore(clock.today())) {
                    OccurrenceStatus.SKIPPED_UNJUSTIFIED
                } else {
                    OccurrenceStatus.PLANNED
                }
                workoutDao.updateOccurrence(occurrence.copy(status = status, updatedAt = now))
            }
        }
    }

    override suspend fun skipOccurrence(
        occurrenceId: String,
        justified: Boolean,
        reason: SkipReason?,
        note: String?,
        today: LocalDate,
        now: Instant,
    ) {
        database.withTransaction {
            val occurrence = workoutDao.getOccurrence(occurrenceId) ?: return@withTransaction
            val updated = occurrence.copy(
                status = if (justified) OccurrenceStatus.SKIPPED_JUSTIFIED else OccurrenceStatus.SKIPPED_UNJUSTIFIED,
                skipReason = reason,
                skipNote = note?.trim()?.takeIf { it.isNotEmpty() },
                updatedAt = now,
            )
            workoutDao.updateOccurrence(updated)
            advanceCyclicAfter(updated, today, now)
        }
    }

    override suspend fun skipToNextSession(
        occurrenceId: String,
        today: LocalDate,
        now: Instant,
    ) {
        database.withTransaction {
            val occurrence = workoutDao.getOccurrence(occurrenceId) ?: return@withTransaction
            val plan = planDao.getPlan(occurrence.planId) ?: return@withTransaction
            if (plan.scheduleType != ScheduleType.CYCLIC_ROTATION) return@withTransaction
            val steps = planDao.getCycleSteps(occurrence.planId)
            if (steps.isEmpty()) return@withTransaction
            val state = planDao.getCycleState(occurrence.planId) ?: return@withTransaction
            val currentIndex = state.nextStepIndex.coerceIn(0, steps.lastIndex)
            val nextIndex = (currentIndex + 1) % steps.size
            val nextStep = steps[nextIndex]
            val nextIsRest = nextStep.stepType == StepType.REST
            val newOccurrenceId = UUID.randomUUID().toString()
            val relocated = occurrence.copy(
                status = OccurrenceStatus.RESCHEDULED,
                skipReason = null,
                skipNote = null,
                rescheduledToId = newOccurrenceId,
                rescheduledToDate = today,
                updatedAt = now,
            )
            workoutDao.updateOccurrence(relocated)
            workoutDao.upsertOccurrence(
                ScheduledOccurrenceEntity(
                    id = newOccurrenceId,
                    planId = occurrence.planId,
                    planSessionId = if (nextIsRest) null else nextStep.planSessionId,
                    stepType = nextStep.stepType,
                    plannedDate = today,
                    status = if (nextIsRest) OccurrenceStatus.REST else OccurrenceStatus.PLANNED,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            planDao.upsertCycleState(
                state.copy(
                    nextStepIndex = nextIndex,
                    nextDate = today,
                    updatedAt = now,
                ),
            )
        }
    }

    override suspend fun unjustifyOccurrence(
        occurrenceId: String,
        today: LocalDate,
        now: Instant,
    ) {
        database.withTransaction {
            val occurrence = workoutDao.getOccurrence(occurrenceId) ?: return@withTransaction
            if (occurrence.status != OccurrenceStatus.SKIPPED_JUSTIFIED) return@withTransaction
            val restored = occurrence.copy(
                status = OccurrenceStatus.PLANNED,
                skipReason = null,
                skipNote = null,
                updatedAt = now,
            )
            workoutDao.updateOccurrence(restored)
            val plan = planDao.getPlan(occurrence.planId) ?: return@withTransaction
            if (plan.scheduleType != ScheduleType.CYCLIC_ROTATION) return@withTransaction
            if (occurrence.plannedDate != today) return@withTransaction
            val steps = planDao.getCycleSteps(occurrence.planId)
            if (steps.isEmpty()) return@withTransaction
            val state = planDao.getCycleState(occurrence.planId) ?: return@withTransaction
            val previousIndex = (state.nextStepIndex - 1 + steps.size) % steps.size
            val previousStep = steps[previousIndex]
            val targetIndex = if (
                previousStep.stepType == occurrence.stepType &&
                previousStep.planSessionId == occurrence.planSessionId
            ) {
                previousIndex
            } else {
                steps.indexOfFirst {
                    it.stepType == occurrence.stepType && it.planSessionId == occurrence.planSessionId
                }
            }
            if (targetIndex >= 0) {
                planDao.upsertCycleState(
                    state.copy(
                        nextStepIndex = targetIndex,
                        nextDate = today,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    override suspend fun rescheduleOccurrence(occurrenceId: String, targetDate: LocalDate, now: Instant): String? {
        val today = clock.today()
        if (targetDate.isBefore(today)) return null
        return database.withTransaction {
            val occurrence = workoutDao.getOccurrence(occurrenceId) ?: return@withTransaction null
            val plan = planDao.getPlan(occurrence.planId) ?: return@withTransaction null
            if (plan.scheduleType == ScheduleType.FIXED_WEEKDAYS) {
                val newId = UUID.randomUUID().toString()
                val updatedOriginal = occurrence.copy(
                    status = OccurrenceStatus.RESCHEDULED,
                    rescheduledToId = newId,
                    rescheduledToDate = targetDate,
                    updatedAt = now,
                )
                val newOccurrence = occurrence.copy(
                    id = newId,
                    plannedDate = targetDate,
                    status = OccurrenceStatus.PLANNED,
                    skipReason = null,
                    skipNote = null,
                    rescheduledToId = null,
                    rescheduledToDate = null,
                    createdAt = now,
                    updatedAt = now,
                )
                workoutDao.updateOccurrence(updatedOriginal)
                workoutDao.upsertOccurrence(newOccurrence)
                newId
            } else {
                val updatedOriginal = occurrence.copy(
                    status = OccurrenceStatus.RESCHEDULED,
                    rescheduledToDate = targetDate,
                    updatedAt = now,
                )
                workoutDao.updateOccurrence(updatedOriginal)
                val state = planDao.getCycleState(occurrence.planId) ?: PlanCycleStateEntity(
                    planId = occurrence.planId,
                    nextStepIndex = 0,
                    nextDate = targetDate,
                    startedAt = now,
                    updatedAt = now,
                )
                planDao.upsertCycleState(state.copy(nextDate = targetDate, updatedAt = now))
                null
            }
        }
    }

    private suspend fun advanceCyclicAfter(occurrence: ScheduledOccurrenceEntity, today: LocalDate, now: Instant) {
        val plan = planDao.getPlan(occurrence.planId) ?: return
        if (plan.scheduleType != ScheduleType.CYCLIC_ROTATION) return
        val steps = planDao.getCycleSteps(occurrence.planId)
        if (steps.isEmpty()) return
        val state = planDao.getCycleState(occurrence.planId) ?: return
        val nextIndex = (state.nextStepIndex + 1) % steps.size
        val nextDate = maxOf(today, occurrence.plannedDate.plusDays(1))
        planDao.upsertCycleState(
            state.copy(nextStepIndex = nextIndex, nextDate = nextDate, updatedAt = now),
        )
    }

    override suspend fun logCardio(
        workoutSessionId: String?,
        type: CardioType,
        distanceKm: Double?,
        durationSec: Int,
        avgHeartRateBpm: Int?,
        intensity: Intensity,
        notes: String?,
        now: Instant,
        today: LocalDate,
    ): String {
        val id = UUID.randomUUID().toString()
        workoutDao.upsertCardioLog(
            CardioLogEntity(
                id = id,
                workoutSessionId = workoutSessionId,
                performedAt = now,
                localDate = today,
                type = type,
                distanceKm = distanceKm,
                durationSec = durationSec,
                avgHeartRateBpm = avgHeartRateBpm,
                intensity = intensity,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
        return id
    }

    override fun observeSessions(): Flow<List<WorkoutSessionEntity>> = workoutDao.observeSessions()

    override fun observeCardioLogs(): Flow<List<CardioLogEntity>> = workoutDao.observeAllCardio()
}
