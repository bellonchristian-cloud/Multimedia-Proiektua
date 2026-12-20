package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStateEntity
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanScheduleDayEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import kotlinx.coroutines.flow.Flow

data class PlanSessionSummaryRow(
    val id: String,
    val name: String,
    val exerciseCount: Int,
    val setCount: Int,
)

@Dao
interface PlanDao {
    @Query("SELECT * FROM plans ORDER BY createdAt DESC")
    fun observePlans(): Flow<List<PlanEntity>>

    @Query("SELECT * FROM plans WHERE isActive = 1 LIMIT 1")
    fun observeActivePlan(): Flow<PlanEntity?>

    @Query("SELECT * FROM plans WHERE isActive = 1 LIMIT 1")
    suspend fun getActivePlan(): PlanEntity?

    @Query("SELECT * FROM plans WHERE id = :planId")
    suspend fun getPlan(planId: String): PlanEntity?

    @Query("SELECT * FROM plans WHERE id = :planId")
    fun observePlan(planId: String): Flow<PlanEntity?>

    @Query("SELECT COUNT(*) FROM plans")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: PlanEntity)

    @Update
    suspend fun updatePlan(plan: PlanEntity)

    @Query("DELETE FROM plans WHERE id = :planId")
    suspend fun deletePlan(planId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScheduleDays(days: List<PlanScheduleDayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCycleSteps(steps: List<PlanCycleStepEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCycleState(state: PlanCycleStateEntity)

    @Query("SELECT * FROM plan_schedule_days WHERE planId = :planId ORDER BY dayOfWeek")
    suspend fun getScheduleDays(planId: String): List<PlanScheduleDayEntity>

    @Query("SELECT * FROM plan_cycle_steps WHERE planId = :planId ORDER BY orderIndex")
    suspend fun getCycleSteps(planId: String): List<PlanCycleStepEntity>

    @Query("SELECT * FROM plan_cycle_state WHERE planId = :planId")
    suspend fun getCycleState(planId: String): PlanCycleStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: PlanSessionEntity)

    @Update
    suspend fun updateSession(session: PlanSessionEntity)

    @Update
    suspend fun updateExercises(exercises: List<PlanExerciseEntity>)

    @Update
    suspend fun updateSets(sets: List<PlanSetEntity>)

    @Query("SELECT * FROM plan_sessions WHERE planId = :planId ORDER BY orderIndex")
    suspend fun getSessions(planId: String): List<PlanSessionEntity>

    @Query(
        """
        SELECT ps.id AS id, ps.name AS name,
               COUNT(DISTINCT pe.id) AS exerciseCount,
               COUNT(pls.id) AS setCount
        FROM plan_sessions ps
        LEFT JOIN plan_exercises pe ON pe.planSessionId = ps.id
        LEFT JOIN plan_sets pls ON pls.planExerciseId = pe.id
        WHERE ps.planId = :planId
        GROUP BY ps.id, ps.name, ps.orderIndex
        ORDER BY ps.orderIndex
        """,
    )
    suspend fun getSessionSummaries(planId: String): List<PlanSessionSummaryRow>

    @Query("SELECT * FROM plan_sessions WHERE id = :sessionId")
    suspend fun getSession(sessionId: String): PlanSessionEntity?

    @Query("DELETE FROM plan_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercises(exercises: List<PlanExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSets(sets: List<PlanSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCardioTemplates(templates: List<CardioTemplateEntity>)

    @Query("SELECT * FROM cardio_templates WHERE planSessionId = :sessionId")
    suspend fun getCardioTemplates(sessionId: String): List<CardioTemplateEntity>

    @Query("SELECT * FROM plan_exercises WHERE planSessionId = :sessionId ORDER BY orderIndex")
    suspend fun getExercises(sessionId: String): List<PlanExerciseEntity>

    @Query("SELECT * FROM plan_exercises WHERE id = :id")
    suspend fun getExercise(id: String): PlanExerciseEntity?

    @Query("SELECT * FROM plan_sets WHERE planExerciseId = :planExerciseId ORDER BY setIndex")
    suspend fun getSets(planExerciseId: String): List<PlanSetEntity>

    @Query("SELECT * FROM plan_sets WHERE planExerciseId IN (:planExerciseIds) ORDER BY planExerciseId, setIndex")
    suspend fun getSetsForExercises(planExerciseIds: List<String>): List<PlanSetEntity>

    @Query("DELETE FROM plan_exercises WHERE id = :planExerciseId")
    suspend fun deletePlanExercise(planExerciseId: String)

    @Query("DELETE FROM plan_sets WHERE id = :planSetId")
    suspend fun deletePlanSet(planSetId: String)

    @Query("DELETE FROM plan_schedule_days WHERE planId = :planId AND dayOfWeek = :dayOfWeek")
    suspend fun deleteScheduleDay(planId: String, dayOfWeek: Int)

    @Query("DELETE FROM plan_cycle_steps WHERE planId = :planId")
    suspend fun deleteCycleSteps(planId: String)

    @Query("DELETE FROM plan_cycle_steps WHERE id = :stepId")
    suspend fun deleteCycleStep(stepId: String)

    @Query("DELETE FROM plan_cycle_state WHERE planId = :planId")
    suspend fun deleteCycleState(planId: String)

    @Query("DELETE FROM plan_schedule_days WHERE planId = :planId")
    suspend fun deleteScheduleDays(planId: String)

    @Query("UPDATE plans SET isActive = 0 WHERE isActive = 1")
    suspend fun deactivateAllPlans()

    @Query("DELETE FROM cardio_templates WHERE id = :id")
    suspend fun deleteCardioTemplate(id: String)

    @Query("DELETE FROM plan_sessions WHERE planId = :planId")
    suspend fun deleteSessionsForPlan(planId: String)
}
