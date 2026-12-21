package eus.christian.myapplication.domain.repository

import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.StepType
import kotlinx.coroutines.flow.Flow

data class PlanSessionSummary(
    val id: String,
    val name: String,
    val exerciseCount: Int,
    val setCount: Int,
)

interface PlanRepository {
    fun observePlans(): Flow<List<PlanEntity>>
    fun observeActivePlan(): Flow<PlanEntity?>
    fun observePlan(planId: String): Flow<PlanEntity?>
    suspend fun getPlan(planId: String): PlanEntity?
    suspend fun createPlan(name: String, description: String?, scheduleType: ScheduleType): String
    suspend fun updatePlan(plan: PlanEntity)
    suspend fun setActivePlan(planId: String)
    suspend fun deletePlan(planId: String)

    suspend fun getSessions(planId: String): List<PlanSessionEntity>
    suspend fun getSessionSummaries(planId: String): List<PlanSessionSummary>
    suspend fun getSession(sessionId: String): PlanSessionEntity?
    suspend fun addSession(planId: String, name: String, type: SessionType): String
    suspend fun updateSession(session: PlanSessionEntity)
    suspend fun deleteSession(sessionId: String)

    suspend fun getScheduleDays(planId: String): List<PlanScheduleDayEntity>
    suspend fun setScheduleDay(planId: String, dayOfWeek: Int, stepType: StepType, planSessionId: String?)
    suspend fun clearScheduleDay(planId: String, dayOfWeek: Int)

    suspend fun getCycleSteps(planId: String): List<PlanCycleStepEntity>
    suspend fun getCycleState(planId: String): PlanCycleStateEntity?
    suspend fun addCycleStep(planId: String, stepType: StepType, planSessionId: String?, label: String?): String
    suspend fun removeCycleStep(planId: String, stepId: String)

    suspend fun getPlanExercises(sessionId: String): List<PlanExerciseEntity>
    suspend fun addExerciseToSession(sessionId: String, exerciseId: String): String
    suspend fun removePlanExercise(planExerciseId: String)
    suspend fun updatePlanExercise(exercise: PlanExerciseEntity)
    suspend fun reorderPlanExercises(sessionId: String, orderedPlanExerciseIds: List<String>)

    suspend fun getPlanSets(planExerciseId: String): List<PlanSetEntity>
    suspend fun getPlanSetsForExercises(planExerciseIds: List<String>): List<PlanSetEntity>
    suspend fun addSet(
        planExerciseId: String,
        repMin: Int,
        repMax: Int,
        targetWeightKg: Double?,
        targetRir: Int?,
        isWarmup: Boolean,
        isPerSide: Boolean = false,
    ): String
    suspend fun updateSet(set: PlanSetEntity)
    suspend fun deleteSet(setId: String)

    suspend fun getCardioTemplates(sessionId: String): List<CardioTemplateEntity>
    suspend fun addCardioTemplate(sessionId: String, type: CardioType, distanceKm: Double?, durationSec: Int?, intensity: Intensity?): String
    suspend fun deleteCardioTemplate(id: String)
}
