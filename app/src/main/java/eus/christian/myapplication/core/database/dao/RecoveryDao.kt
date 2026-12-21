package eus.christian.myapplication.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import eus.christian.myapplication.core.database.entity.CalibrationEventEntity
import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity
import eus.christian.myapplication.domain.model.CheckinReason
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

data class RecoverySetRow(
    val exerciseId: String,
    val completedAt: Instant?,
    val reps: Int?,
    val repsRight: Int?,
    val rir: Int?,
    val targetRir: Int?,
    val isWarmup: Boolean,
    val isPerSide: Boolean,
)

@Dao
interface RecoveryDao {
    @Query("SELECT * FROM recovery_calibrations")
    suspend fun getAllCalibrations(): List<RecoveryCalibrationEntity>

    @Query("SELECT * FROM recovery_calibrations WHERE muscleId = :muscleId")
    suspend fun getCalibration(muscleId: String): RecoveryCalibrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalibrations(calibrations: List<RecoveryCalibrationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalibrationEvent(event: CalibrationEventEntity)

    @Query("SELECT * FROM calibration_events WHERE muscleId = :muscleId ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getCalibrationEvents(muscleId: String, limit: Int = 50): List<CalibrationEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckin(checkin: DailyCheckinEntity)

    @Query("SELECT * FROM daily_checkins WHERE localDate = :date")
    suspend fun getCheckinsForDate(date: LocalDate): List<DailyCheckinEntity>

    @Query("SELECT * FROM daily_checkins ORDER BY localDate DESC LIMIT :limit")
    fun observeCheckinHistory(limit: Int = 30): Flow<List<DailyCheckinEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContext(context: ContextLogEntity)

    @Query("SELECT * FROM context_logs WHERE localDate = :date")
    suspend fun getContext(date: LocalDate): ContextLogEntity?

    @Query(
        """
        SELECT se.exerciseId AS exerciseId,
               l.completedAt AS completedAt,
               l.reps AS reps,
               l.repsRight AS repsRight,
               l.rir AS rir,
               s.targetRir AS targetRir,
               s.isWarmup AS isWarmup,
               s.isPerSide AS isPerSide
        FROM set_logs l
        INNER JOIN session_sets s ON s.id = l.sessionSetId
        INNER JOIN session_exercises se ON se.id = s.sessionExerciseId
        INNER JOIN exercises e ON e.id = se.exerciseId
        WHERE l.completed = 1 AND l.completedAt IS NOT NULL AND l.completedAt >= :sinceMillis
          AND COALESCE(e.isStretch, 0) = 0
        """,
    )
    suspend fun getRecoverySetRows(sinceMillis: Long): List<RecoverySetRow>

    @Query(
        """
        SELECT COUNT(*) FROM daily_checkins
        WHERE muscleId = :muscleId AND reasonCode = :reason AND localDate >= :fromDate
        """,
    )
    suspend fun countCheckinsWithReasonSince(muscleId: String, reason: CheckinReason, fromDate: LocalDate): Int

    @Query("SELECT * FROM daily_checkins ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentCheckins(limit: Int): List<DailyCheckinEntity>

    @Query("SELECT * FROM daily_checkins WHERE localDate = :date AND muscleId = :muscleId LIMIT 1")
    suspend fun getCheckin(date: LocalDate, muscleId: String): DailyCheckinEntity?

    @Query("SELECT * FROM daily_checkins WHERE id = :id LIMIT 1")
    suspend fun getCheckinById(id: String): DailyCheckinEntity?

    @Query("SELECT * FROM daily_checkins WHERE muscleId = :muscleId ORDER BY createdAt ASC, id ASC")
    suspend fun getCheckinsForMuscle(muscleId: String): List<DailyCheckinEntity>

    @Query("DELETE FROM daily_checkins WHERE id = :id")
    suspend fun deleteCheckinById(id: String)

    @Query("DELETE FROM calibration_events WHERE checkinId = :checkinId")
    suspend fun deleteCalibrationEventsForCheckin(checkinId: String)

    @Query("DELETE FROM recovery_calibrations WHERE muscleId = :muscleId")
    suspend fun deleteCalibration(muscleId: String)

    @Query("DELETE FROM daily_checkins WHERE muscleId IN ('knees', 'ankles')")
    suspend fun deleteRetiredCheckins()

    @Query("DELETE FROM recovery_calibrations WHERE muscleId IN ('knees', 'ankles')")
    suspend fun deleteRetiredCalibrations()

    @Query("DELETE FROM calibration_events WHERE muscleId IN ('knees', 'ankles')")
    suspend fun deleteRetiredCalibrationEvents()

    @Query("SELECT COUNT(DISTINCT localDate) FROM daily_checkins")
    suspend fun countCheckins(): Int
}
