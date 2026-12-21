package eus.christian.myapplication.data.repository

import androidx.room.withTransaction
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.dao.PlanDao
import eus.christian.myapplication.core.database.dao.WorkoutDao
import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.ProgressionMode
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.repository.PlanRepository
import eus.christian.myapplication.domain.repository.PlanSessionSummary
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

@Singleton
class PlanRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val planDao: PlanDao,
    private val workoutDao: WorkoutDao,
    private val clock: AppClock,
    private val preferences: AppPreferences,
) : PlanRepository {

    override fun observePlans(): Flow<List<PlanEntity>> = planDao.observePlans()

    override fun observeActivePlan(): Flow<PlanEntity?> = planDao.observeActivePlan()

    override fun observePlan(planId: String): Flow<PlanEntity?> = planDao.observePlan(planId)

    override suspend fun getPlan(planId: String): PlanEntity? = planDao.getPlan(planId)

    override suspend fun createPlan(name: String, description: String?, scheduleType: ScheduleType): String {
        val now = clock.now()
        val id = UUID.randomUUID().toString()
        planDao.upsertPlan(
            PlanEntity(
                id = id,
                name = name.trim(),
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                scheduleType = scheduleType,
                isActive = false,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return id
    }

    override suspend fun updatePlan(plan: PlanEntity) {
        planDao.updatePlan(plan.copy(updatedAt = clock.now()))
    }

    override suspend fun setActivePlan(planId: String) {
        val now = clock.now()
        val today = clock.today()
        database.withTransaction {
            planDao.deactivateAllPlans()
            val plan = planDao.getPlan(planId) ?: return@withTransaction
            val updated = plan.copy(
                isActive = true,
                activeSince = today,
                archivedAt = null,
                updatedAt = now,
            )
            planDao.updatePlan(updated)
            if (plan.scheduleType == ScheduleType.CYCLIC_ROTATION) {
                planDao.upsertCycleState(
                    PlanCycleStateEntity(
                        planId = planId,
                        nextStepIndex = 0,
                        nextDate = today,
                        startedAt = now,
                        updatedAt = now,
                    ),
                )
            } else {
                planDao.deleteCycleState(planId)
            }
        }
    }

    override suspend fun deletePlan(planId: String) {
        val hasHistory = workoutDao.getOccurrencesForPlan(planId, limit = 1).isNotEmpty()
        if (hasHistory) {
            val plan = planDao.getPlan(planId) ?: return
            planDao.updatePlan(
                plan.copy(
                    isActive = false,
                    archivedAt = clock.now(),
                    updatedAt = clock.now(),
                ),
            )
        } else {
            planDao.deletePlan(planId)
        }
    }

    override suspend fun getSessions(planId: String): List<PlanSessionEntity> = planDao.getSessions(planId)

    override suspend fun getSessionSummaries(planId: String): List<PlanSessionSummary> =
        planDao.getSessionSummaries(planId).map {
            PlanSessionSummary(it.id, it.name, it.exerciseCount, it.setCount)
        }

    override suspend fun getSession(sessionId: String): PlanSessionEntity? = planDao.getSession(sessionId)

    override suspend fun addSession(planId: String, name: String, type: SessionType): String {
        val sessions = planDao.getSessions(planId)
        val id = UUID.randomUUID().toString()
        planDao.upsertSession(
            PlanSessionEntity(
                id = id,
                planId = planId,
                name = name.trim(),
                orderIndex = (sessions.maxOfOrNull { it.orderIndex } ?: -1) + 1,
                type = type,
            ),
        )
        return id
    }

    override suspend fun updateSession(session: PlanSessionEntity) {
        planDao.updateSession(session)
    }

    override suspend fun deleteSession(sessionId: String) {
        planDao.deleteSession(sessionId)
    }

    override suspend fun getScheduleDays(planId: String): List<PlanScheduleDayEntity> =
        planDao.getScheduleDays(planId)

    override suspend fun setScheduleDay(planId: String, dayOfWeek: Int, stepType: StepType, planSessionId: String?) {
        val existing = planDao.getScheduleDays(planId).firstOrNull { it.dayOfWeek == dayOfWeek }
        val id = existing?.id ?: UUID.randomUUID().toString()
        planDao.upsertScheduleDays(
            listOf(
                PlanScheduleDayEntity(
                    id = id,
                    planId = planId,
                    dayOfWeek = dayOfWeek,
                    stepType = stepType,
                    planSessionId = if (stepType == StepType.REST) null else planSessionId,
                ),
            ),
        )
    }

    override suspend fun clearScheduleDay(planId: String, dayOfWeek: Int) {
        planDao.deleteScheduleDay(planId, dayOfWeek)
    }

    override suspend fun getCycleSteps(planId: String): List<PlanCycleStepEntity> =
        planDao.getCycleSteps(planId)

    override suspend fun getCycleState(planId: String): PlanCycleStateEntity? =
        planDao.getCycleState(planId)

    override suspend fun addCycleStep(planId: String, stepType: StepType, planSessionId: String?, label: String?): String {
        val steps = planDao.getCycleSteps(planId)
        val id = UUID.randomUUID().toString()
        planDao.upsertCycleSteps(
            listOf(
                PlanCycleStepEntity(
                    id = id,
                    planId = planId,
                    orderIndex = (steps.maxOfOrNull { it.orderIndex } ?: -1) + 1,
                    stepType = stepType,
                    planSessionId = if (stepType == StepType.REST) null else planSessionId,
                    label = label,
                ),
            ),
        )
        return id
    }

    override suspend fun removeCycleStep(planId: String, stepId: String) {
        database.withTransaction {
            val steps = planDao.getCycleSteps(planId)
            val removedIndex = steps.indexOfFirst { it.id == stepId }
            planDao.deleteCycleStep(stepId)
            val remaining = steps.filterNot { it.id == stepId }
            if (remaining.isEmpty()) {
                planDao.deleteCycleState(planId)
            } else {
                planDao.getCycleState(planId)?.let { state ->
                    val newIndex = when {
                        removedIndex < 0 -> state.nextStepIndex
                        removedIndex < state.nextStepIndex -> state.nextStepIndex - 1
                        removedIndex == state.nextStepIndex -> state.nextStepIndex % remaining.size
                        else -> state.nextStepIndex
                    }.coerceIn(0, remaining.lastIndex)
                    planDao.upsertCycleState(
                        state.copy(nextStepIndex = newIndex, updatedAt = clock.now()),
                    )
                }
            }
        }
    }

    override suspend fun getPlanExercises(sessionId: String): List<PlanExerciseEntity> =
        planDao.getExercises(sessionId)

    override suspend fun addExerciseToSession(sessionId: String, exerciseId: String): String {
        val existing = planDao.getExercises(sessionId)
        val id = UUID.randomUUID().toString()
        planDao.upsertExercises(
            listOf(
                PlanExerciseEntity(
                    id = id,
                    planSessionId = sessionId,
                    exerciseId = exerciseId,
                    orderIndex = (existing.maxOfOrNull { it.orderIndex } ?: -1) + 1,
                    restSec = preferences.effectiveRestSec(exerciseId),
                    targetRir = null,
                    progressionEnabled = true,
                    progressionMode = ProgressionMode.AUTO,
                ),
            ),
        )
        planDao.upsertSets(
            (0 until 3).map { index ->
                PlanSetEntity(
                    id = UUID.randomUUID().toString(),
                    planExerciseId = id,
                    setIndex = index,
                    repMin = 8,
                    repMax = 12,
                )
            },
        )
        return id
    }

    override suspend fun removePlanExercise(planExerciseId: String) {
        planDao.deletePlanExercise(planExerciseId)
    }

    override suspend fun updatePlanExercise(exercise: PlanExerciseEntity) {
        planDao.updateExercises(listOf(exercise))
    }

    override suspend fun reorderPlanExercises(sessionId: String, orderedPlanExerciseIds: List<String>) {
        database.withTransaction {
            val existing = planDao.getExercises(sessionId)
            if (existing.isEmpty()) return@withTransaction
            val byId = existing.associateBy { it.id }
            val reordered = mutableListOf<PlanExerciseEntity>()
            val seen = mutableSetOf<String>()
            orderedPlanExerciseIds.forEach { id ->
                val item = byId[id]
                if (item != null && seen.add(id)) {
                    reordered += item
                }
            }
            existing.forEach { item ->
                if (seen.add(item.id)) {
                    reordered += item
                }
            }
            val updated = reordered.mapIndexed { index, item ->
                if (item.orderIndex == index) item else item.copy(orderIndex = index)
            }
            if (updated.any { updatedItem ->
                    existing.firstOrNull { it.id == updatedItem.id }?.orderIndex != updatedItem.orderIndex
                }
            ) {
                planDao.updateExercises(updated)
            }
        }
    }

    override suspend fun getPlanSets(planExerciseId: String): List<PlanSetEntity> =
        planDao.getSets(planExerciseId)

    override suspend fun getPlanSetsForExercises(planExerciseIds: List<String>): List<PlanSetEntity> =
        if (planExerciseIds.isEmpty()) emptyList() else planDao.getSetsForExercises(planExerciseIds)

    override suspend fun addSet(
        planExerciseId: String,
        repMin: Int,
        repMax: Int,
        targetWeightKg: Double?,
        targetRir: Int?,
        isWarmup: Boolean,
        isPerSide: Boolean,
    ): String {
        val sets = planDao.getSets(planExerciseId)
        val id = UUID.randomUUID().toString()
        planDao.upsertSets(
            listOf(
                PlanSetEntity(
                    id = id,
                    planExerciseId = planExerciseId,
                    setIndex = (sets.maxOfOrNull { it.setIndex } ?: -1) + 1,
                    repMin = repMin,
                    repMax = repMax,
                    targetWeightKg = targetWeightKg,
                    targetRir = targetRir,
                    isWarmup = isWarmup,
                    isPerSide = isPerSide,
                ),
            ),
        )
        return id
    }

    override suspend fun updateSet(set: PlanSetEntity) {
        planDao.updateSets(listOf(set))
    }

    override suspend fun deleteSet(setId: String) {
        planDao.deletePlanSet(setId)
    }

    override suspend fun getCardioTemplates(sessionId: String): List<CardioTemplateEntity> =
        planDao.getCardioTemplates(sessionId)

    override suspend fun addCardioTemplate(
        sessionId: String,
        type: CardioType,
        distanceKm: Double?,
        durationSec: Int?,
        intensity: Intensity?,
    ): String {
        val id = UUID.randomUUID().toString()
        planDao.upsertCardioTemplates(
            listOf(
                CardioTemplateEntity(
                    id = id,
                    planSessionId = sessionId,
                    cardioType = type,
                    targetDistanceKm = distanceKm,
                    targetDurationSec = durationSec,
                    targetIntensity = intensity,
                ),
            ),
        )
        return id
    }

    override suspend fun deleteCardioTemplate(id: String) {
        planDao.deleteCardioTemplate(id)
    }
}
