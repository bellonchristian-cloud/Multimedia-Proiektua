package eus.christian.myapplication.domain.repository

import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.database.entity.SessionExerciseEntity
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.ExerciseChoice
import eus.christian.myapplication.domain.model.LastPerformanceSet
import eus.christian.myapplication.domain.model.SessionDetail
import eus.christian.myapplication.domain.model.SessionVolumeComparison
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.SkipReason
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface WorkoutRepository {
    suspend fun ensureSchedule(today: LocalDate): List<ScheduledOccurrenceEntity>
    suspend fun getTodayOccurrences(today: LocalDate): List<ScheduledOccurrenceEntity>
    suspend fun getOccurrencesForPlan(planId: String): List<ScheduledOccurrenceEntity>
    suspend fun getOccurrencesForPlanBetween(planId: String, from: LocalDate, to: LocalDate): List<ScheduledOccurrenceEntity>
    suspend fun startOrResumeSession(occurrenceId: String, today: LocalDate): String?
    suspend fun getActiveSession(): WorkoutSessionEntity?
    suspend fun getSessionDetail(sessionId: String): SessionDetail?
    suspend fun getCompletedSessionsForDate(date: LocalDate): List<WorkoutSessionEntity>
    suspend fun addLooseExercise(date: LocalDate, exerciseId: String, sessionName: String): String?
    suspend fun addSessionTemplateForDate(date: LocalDate, planSessionId: String): String?
    suspend fun startRepeatSession(sourceSessionId: String, today: LocalDate): String?
    suspend fun logSet(
        setId: String,
        weightKg: Double?,
        reps: Int?,
        rir: Int?,
        completed: Boolean,
        now: java.time.Instant,
        notes: String? = null,
        recordPr: Boolean = true,
        repsRight: Int? = null,
    )
    suspend fun updateSetType(setId: String, setType: SetType, restSec: Int?)
    suspend fun updateSetNotes(setId: String, notes: String?)
    suspend fun updateExerciseOrder(sessionId: String, orderedExerciseIds: List<String>)

    suspend fun updateExerciseRest(sessionExerciseId: String, restSec: Int)
    suspend fun addExerciseToSession(sessionId: String, exerciseId: String): String?
    suspend fun removeSessionExercise(sessionExerciseId: String)
    suspend fun swapSessionExercise(sessionExerciseId: String, newExerciseId: String): Boolean
    suspend fun setSessionLight(sessionId: String, isLight: Boolean, now: java.time.Instant)
    suspend fun searchExercises(query: String, lang: String, limit: Int = 40): List<ExerciseChoice>
    suspend fun getExerciseChoice(exerciseId: String, lang: String): ExerciseChoice?
    suspend fun getLastExercisePerformance(exerciseId: String): List<LastPerformanceSet>
    suspend fun getSessionVolumeComparison(sessionId: String): SessionVolumeComparison
    suspend fun addExtraSet(sessionExerciseId: String): String?
    suspend fun deleteSessionSet(setId: String)
    suspend fun finishSession(sessionId: String, today: LocalDate, now: java.time.Instant)
    suspend fun discardSession(sessionId: String, occurrenceId: String?, now: java.time.Instant)
    suspend fun deleteCompletedSession(sessionId: String, now: java.time.Instant)
    suspend fun skipOccurrence(occurrenceId: String, justified: Boolean, reason: SkipReason?, note: String?, today: LocalDate, now: java.time.Instant)
    suspend fun skipToNextSession(occurrenceId: String, today: LocalDate, now: java.time.Instant)
    suspend fun unjustifyOccurrence(occurrenceId: String, today: LocalDate, now: java.time.Instant)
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
