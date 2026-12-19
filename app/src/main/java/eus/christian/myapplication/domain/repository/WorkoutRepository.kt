package eus.christian.myapplication.domain.repository

import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.SessionDetail
import eus.christian.myapplication.domain.model.SkipReason
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface WorkoutRepository {
    suspend fun ensureSchedule(today: LocalDate): List<ScheduledOccurrenceEntity>
    suspend fun getTodayOccurrences(today: LocalDate): List<ScheduledOccurrenceEntity>
    suspend fun getOccurrencesForPlan(planId: String): List<ScheduledOccurrenceEntity>
    suspend fun startOrResumeSession(occurrenceId: String, today: LocalDate): String?
    suspend fun getActiveSession(): WorkoutSessionEntity?
    suspend fun getSessionDetail(sessionId: String): SessionDetail?
    suspend fun logSet(setId: String, weightKg: Double?, reps: Int?, rir: Int?, completed: Boolean, now: java.time.Instant)
    suspend fun addExtraSet(sessionExerciseId: String): String?
    suspend fun deleteSessionSet(setId: String)
    suspend fun finishSession(sessionId: String, today: LocalDate, now: java.time.Instant)
    suspend fun discardSession(sessionId: String, occurrenceId: String?, now: java.time.Instant)
    suspend fun skipOccurrence(occurrenceId: String, justified: Boolean, reason: SkipReason?, note: String?, today: LocalDate, now: java.time.Instant)
    suspend fun rescheduleOccurrence(occurrenceId: String, targetDate: LocalDate, now: java.time.Instant): String?
    suspend fun logCardio(
        workoutSessionId: String?,
        type: CardioType,
        distanceKm: Double?,
        durationSec: Int,
        avgHeartRateBpm: Int?,
        intensity: Intensity,
        notes: String?,
        now: java.time.Instant,
        today: LocalDate,
    ): String
    fun observeSessions(): Flow<List<WorkoutSessionEntity>>
    fun observeCardioLogs(): Flow<List<CardioLogEntity>>
}
