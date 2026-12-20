package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.SessionStatus
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class LastExerciseSetRow(
    val sessionId: String,
    val weightKg: Double?,
    val reps: Int?,
    val repsRight: Int?,
    val rir: Int?,
    val targetRir: Int?,
    val isWarmup: Boolean,
    val isPerSide: Boolean,
    val completedAt: Instant?,
)

data class VolumeSetRow(
    val exerciseId: String,
    val weightKg: Double?,
    val reps: Int?,
    val repsRight: Int?,
    val isPerSide: Boolean,
    val equipment: String? = null,
)

data class CompletedWorkingSetRow(
    val exerciseId: String,
    val isPerSide: Boolean,
)
data class StrengthEvolutionRow(
    val exerciseId: String,
    val sessionId: String,
    val localDate: LocalDate,
    val weightKg: Double?,
    val reps: Int?,
    val repsRight: Int?,
    val rir: Int?,
    val isPerSide: Boolean,
    val equipment: String? = null,
)

data class SessionSetLogRow(
    val setId: String,
    val sessionExerciseId: String,
    val setIndex: Int,
    val repMin: Int,
    val repMax: Int,
    val targetWeightKg: Double?,
    val targetRir: Int?,
    val isWarmup: Boolean,
    val isExtraAdded: Boolean,
    val isPerSide: Boolean,
    val setType: SetType,
    val restSec: Int?,
    val logId: String?,
    val logWeightKg: Double?,
    val logReps: Int?,
    val logRepsRight: Int?,
    val logRir: Int?,
    val logCompleted: Boolean?,
    val logCompletedAt: Instant?,
    val logNotes: String?,
)

@Dao
interface WorkoutDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOccurrence(occurrence: ScheduledOccurrenceEntity)

    @Query("SELECT * FROM scheduled_occurrences WHERE plannedDate = :date ORDER BY createdAt")
    fun observeOccurrencesForDate(date: LocalDate): Flow<List<ScheduledOccurrenceEntity>>

    @Query("SELECT * FROM scheduled_occurrences WHERE plannedDate = :date ORDER BY createdAt")
    suspend fun getOccurrencesForDate(date: LocalDate): List<ScheduledOccurrenceEntity>

    @Query("SELECT * FROM scheduled_occurrences WHERE plannedDate BETWEEN :from AND :to ORDER BY plannedDate")
    suspend fun getOccurrencesBetween(from: LocalDate, to: LocalDate): List<ScheduledOccurrenceEntity>

    @Query("SELECT * FROM scheduled_occurrences WHERE id = :id")
    suspend fun getOccurrence(id: String): ScheduledOccurrenceEntity?

    @Query("SELECT * FROM scheduled_occurrences WHERE planId = :planId AND plannedDate = :date ORDER BY createdAt")
    suspend fun getOccurrencesForPlanDate(planId: String, date: LocalDate): List<ScheduledOccurrenceEntity>

    @Query("SELECT * FROM scheduled_occurrences WHERE planId = :planId AND plannedDate BETWEEN :from AND :to ORDER BY plannedDate, createdAt")
    suspend fun getOccurrencesForPlanBetween(
        planId: String,
        from: LocalDate,
        to: LocalDate,
    ): List<ScheduledOccurrenceEntity>

    @Query("SELECT * FROM scheduled_occurrences WHERE planId = :planId ORDER BY plannedDate DESC LIMIT :limit")
    suspend fun getOccurrencesForPlan(planId: String, limit: Int = 100): List<ScheduledOccurrenceEntity>

    @Query("UPDATE scheduled_occurrences SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateOccurrenceStatus(id: String, status: OccurrenceStatus, updatedAt: java.time.Instant)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOccurrences(occurrences: List<ScheduledOccurrenceEntity>)

    @Update
    suspend fun updateOccurrence(occurrence: ScheduledOccurrenceEntity)

    @Update
    suspend fun updateOccurrences(occurrences: List<ScheduledOccurrenceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: String): WorkoutSessionEntity?

    @Query(
        """
        SELECT * FROM workout_sessions
        WHERE localDate = :date AND status = 'COMPLETED'
          AND occurrenceId IS NULL AND planId IS NULL AND planSessionId IS NULL
        ORDER BY createdAt DESC LIMIT 1
        """,
    )
    suspend fun getLooseSessionForDate(date: LocalDate): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE occurrenceId = :occurrenceId LIMIT 1")
    suspend fun getSessionForOccurrence(occurrenceId: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE localDate = :date AND status = 'COMPLETED' ORDER BY startedAt")
    suspend fun getCompletedSessionsForDate(date: LocalDate): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' AND localDate BETWEEN :from AND :to ORDER BY localDate, startedAt")
    suspend fun getCompletedSessionsBetween(from: LocalDate, to: LocalDate): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE status = :status ORDER BY startedAt DESC LIMIT 1")
    suspend fun getLatestSessionWithStatus(status: SessionStatus = SessionStatus.IN_PROGRESS): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY localDate DESC, startedAt DESC")
    fun observeSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = :status")
    suspend fun countSessionsWithStatus(status: SessionStatus = SessionStatus.COMPLETED): Int

    @Query("SELECT COUNT(*) FROM scheduled_occurrences WHERE status = :status")
    suspend fun countOccurrencesWithStatus(status: OccurrenceStatus): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessionExercises(exercises: List<SessionExerciseEntity>)

    @Update
    suspend fun updateSessionExercises(exercises: List<SessionExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessionSets(sets: List<SessionSetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetLogs(logs: List<SetLogEntity>)

    @Update
    suspend fun updateSetLog(log: SetLogEntity)

    @Query("SELECT * FROM session_exercises WHERE workoutSessionId = :sessionId ORDER BY orderIndex")
    suspend fun getSessionExercises(sessionId: String): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_sets WHERE sessionExerciseId = :sessionExerciseId ORDER BY setIndex")
    suspend fun getSessionSets(sessionExerciseId: String): List<SessionSetEntity>

    @Query(
        """
        SELECT s.* FROM session_sets s
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        WHERE se.workoutSessionId = :sessionId
        ORDER BY se.orderIndex, s.setIndex
        """,
    )
    suspend fun getSessionSetsForSession(sessionId: String): List<SessionSetEntity>

    @Query(
        """
        SELECT s.id AS setId, s.sessionExerciseId AS sessionExerciseId, s.setIndex AS setIndex,
               s.repMin AS repMin, s.repMax AS repMax, s.targetWeightKg AS targetWeightKg,
               s.targetRir AS targetRir, s.isWarmup AS isWarmup, s.isExtraAdded AS isExtraAdded,
               s.isPerSide AS isPerSide, s.setType AS setType, s.restSec AS restSec,
               l.id AS logId, l.weightKg AS logWeightKg, l.reps AS logReps, l.repsRight AS logRepsRight,
               l.rir AS logRir, l.completed AS logCompleted, l.completedAt AS logCompletedAt,
               l.notes AS logNotes
        FROM session_sets s
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        LEFT JOIN set_logs l ON l.sessionSetId = s.id
        WHERE se.workoutSessionId = :sessionId
        ORDER BY se.orderIndex, s.setIndex
        """,
    )
    suspend fun getSessionSetLogs(sessionId: String): List<SessionSetLogRow>

    @Query("SELECT * FROM set_logs WHERE sessionSetId = :sessionSetId")
    suspend fun getSetLog(sessionSetId: String): SetLogEntity?

    @Query("SELECT * FROM session_sets WHERE id = :setId")
    suspend fun getSessionSet(setId: String): SessionSetEntity?

    @Query("SELECT * FROM session_exercises WHERE id = :id")
    suspend fun getSessionExercise(id: String): SessionExerciseEntity?

    @Query(
        """
        SELECT ws.id AS sessionId, l.weightKg AS weightKg, l.reps AS reps, l.repsRight AS repsRight, l.rir AS rir,
               s.targetRir AS targetRir, s.isWarmup AS isWarmup, s.isPerSide AS isPerSide,
               l.completedAt AS completedAt
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        WHERE se.exerciseId = :exerciseId AND l.completed = 1 AND ws.status = 'COMPLETED'
        ORDER BY l.completedAt DESC
        LIMIT 60
        """,
    )
    suspend fun getRecentCompletedSetsForExercise(exerciseId: String): List<LastExerciseSetRow>

    @Query(
        """
        SELECT COALESCE(SUM(
            (COALESCE(l.weightKg, 0) + CASE
                WHEN LOWER(TRIM(COALESCE(e.equipment, ''))) IN ('body weight', 'bodyweight')
                THEN COALESCE((SELECT w.weightKg FROM body_weight_log w ORDER BY w.measuredAt DESC LIMIT 1), 0)
                ELSE 0
            END) * CASE
                WHEN s.isPerSide THEN COALESCE(l.reps, 0) + COALESCE(l.repsRight, l.reps, 0)
                ELSE COALESCE(l.reps, 0)
            END
        ), 0)
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        LEFT JOIN exercises e ON e.id = se.exerciseId
        WHERE l.completed = 1 AND s.isWarmup = 0
        """,
    )
    suspend fun totalVolumeKg(): Double

    @Query(
        """
        SELECT se.exerciseId AS exerciseId,
               l.weightKg AS weightKg,
               l.reps AS reps,
               l.repsRight AS repsRight,
               s.isPerSide AS isPerSide,
               e.equipment AS equipment
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        LEFT JOIN exercises e ON e.id = se.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        WHERE l.completed = 1 AND s.isWarmup = 0 AND ws.status = 'COMPLETED'
          AND COALESCE(e.isStretch, 0) = 0
        """,
    )
    suspend fun getVolumeSetRows(): List<VolumeSetRow>

    @Query(
        """
        SELECT se.exerciseId AS exerciseId,
               s.isPerSide AS isPerSide
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        LEFT JOIN exercises e ON e.id = se.exerciseId
        WHERE l.completed = 1 AND s.isWarmup = 0 AND ws.status = 'COMPLETED'
          AND ws.localDate BETWEEN :from AND :to
          AND COALESCE(e.isStretch, 0) = 0
        """,
    )
    suspend fun getCompletedWorkingSetRows(from: LocalDate, to: LocalDate): List<CompletedWorkingSetRow>

    @Query(
        """
        SELECT se.exerciseId AS exerciseId,
               ws.id AS sessionId,
               ws.localDate AS localDate,
               l.weightKg AS weightKg,
               l.reps AS reps,
               l.repsRight AS repsRight,
               l.rir AS rir,
               s.isPerSide AS isPerSide,
               e.equipment AS equipment
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        LEFT JOIN exercises e ON e.id = se.exerciseId
        WHERE l.completed = 1 AND s.isWarmup = 0 AND ws.status = 'COMPLETED'
          AND l.reps > 0 AND se.exerciseId = :exerciseId
          AND COALESCE(e.isStretch, 0) = 0
        ORDER BY ws.localDate ASC, ws.startedAt ASC, l.completedAt ASC
        """,
    )
    suspend fun getStrengthEvolutionRows(exerciseId: String): List<StrengthEvolutionRow>

    @Query(
        """
        SELECT COALESCE(SUM(
            (COALESCE(l.weightKg, 0) + CASE
                WHEN LOWER(TRIM(COALESCE(e.equipment, ''))) IN ('body weight', 'bodyweight')
                THEN COALESCE((SELECT w.weightKg FROM body_weight_log w ORDER BY w.measuredAt DESC LIMIT 1), 0)
                ELSE 0
            END) * CASE
                WHEN s.isPerSide THEN COALESCE(l.reps, 0) + COALESCE(l.repsRight, l.reps, 0)
                ELSE COALESCE(l.reps, 0)
            END
        ), 0)
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        LEFT JOIN exercises e ON e.id = se.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        WHERE l.completed = 1 AND s.isWarmup = 0
          AND ws.status = 'COMPLETED' AND ws.localDate BETWEEN :from AND :to
        """,
    )
    suspend fun volumeKgBetween(from: LocalDate, to: LocalDate): Double

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = 'COMPLETED' AND localDate BETWEEN :from AND :to")
    suspend fun countCompletedSessionsBetween(from: LocalDate, to: LocalDate): Int

    @Query(
        """
        SELECT COUNT(*) FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        WHERE l.completed = 1 AND s.isWarmup = 0 AND ws.status = 'COMPLETED'
          AND ws.localDate BETWEEN :from AND :to
        """,
    )
    suspend fun countCompletedWorkingSetsBetween(from: LocalDate, to: LocalDate): Int

    @Query("SELECT COUNT(*) FROM cardio_logs")
    suspend fun countCardio(): Int

    @Query(
        """
        SELECT COUNT(*) FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        WHERE l.completed = 1 AND s.isWarmup = 0 AND ws.status = 'COMPLETED'
          AND l.rir = 0 AND ws.localDate BETWEEN :from AND :to
        """,
    )
    suspend fun countCompletedFailureSetsBetween(from: LocalDate, to: LocalDate): Int

    @Query("SELECT COALESCE(SUM(COALESCE(distanceKm, 0)), 0) FROM cardio_logs")
    suspend fun sumCardioKm(): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCardioLog(log: CardioLogEntity)

    @Query("SELECT * FROM cardio_logs WHERE localDate = :date ORDER BY performedAt")
    suspend fun getCardioForDate(date: LocalDate): List<CardioLogEntity>

    @Query("SELECT * FROM cardio_logs WHERE workoutSessionId = :sessionId ORDER BY performedAt")
    suspend fun getCardioForSession(sessionId: String): List<CardioLogEntity>

    @Query("SELECT * FROM cardio_logs ORDER BY performedAt DESC")
    fun observeAllCardio(): Flow<List<CardioLogEntity>>

    @Query("SELECT * FROM cardio_logs ORDER BY performedAt DESC")
    suspend fun getAllCardio(): List<CardioLogEntity>

    @Query("SELECT * FROM cardio_logs WHERE performedAt >= :sinceMillis ORDER BY performedAt DESC")
    suspend fun getCardioSince(sinceMillis: Long): List<CardioLogEntity>

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("UPDATE workout_sessions SET status = :status, finishedAt = :finishedAt, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun finishSession(sessionId: String, status: SessionStatus, finishedAt: java.time.Instant, updatedAt: java.time.Instant)

    @Query("DELETE FROM session_sets WHERE id = :setId")
    suspend fun deleteSessionSet(setId: String)

    @Query("DELETE FROM session_exercises WHERE id = :sessionExerciseId")
    suspend fun deleteSessionExercise(sessionExerciseId: String)

    @Query("DELETE FROM set_logs WHERE sessionSetId IN (SELECT id FROM session_sets WHERE sessionExerciseId = :sessionExerciseId)")
    suspend fun deleteSetLogsForExercise(sessionExerciseId: String)

    @Query("SELECT * FROM workout_sessions WHERE planSessionId = :planSessionId AND status = 'COMPLETED' AND id != :excludeSessionId ORDER BY finishedAt DESC LIMIT 1")
    suspend fun getPreviousCompletedSession(planSessionId: String, excludeSessionId: String): WorkoutSessionEntity?

    @Query(
        """
        SELECT COALESCE(SUM(
            (COALESCE(l.weightKg, 0) + CASE
                WHEN LOWER(TRIM(COALESCE(e.equipment, ''))) IN ('body weight', 'bodyweight')
                THEN COALESCE((SELECT w.weightKg FROM body_weight_log w ORDER BY w.measuredAt DESC LIMIT 1), 0)
                ELSE 0
            END) * CASE
                WHEN s.isPerSide THEN COALESCE(l.reps, 0) + COALESCE(l.repsRight, l.reps, 0)
                ELSE COALESCE(l.reps, 0)
            END
        ), 0)
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        LEFT JOIN exercises e ON e.id = se.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = se.workoutSessionId
        WHERE l.completed = 1 AND s.isWarmup = 0 AND ws.id = :sessionId
        """,
    )
    suspend fun volumeKgForSession(sessionId: String): Double

    @Query("UPDATE session_sets SET repMin = :repMin, repMax = :repMax, targetWeightKg = :targetWeightKg, targetRir = :targetRir, isWarmup = :isWarmup, setType = :setType, restSec = :restSec WHERE id = :setId")
    suspend fun updateSessionSet(
        setId: String,
        repMin: Int,
        repMax: Int,
        targetWeightKg: Double?,
        targetRir: Int?,
        isWarmup: Boolean,
        setType: String,
        restSec: Int?,
    )
}
