package eus.christian.myapplication.data

import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.AchievementStateEntity
import eus.christian.myapplication.domain.engine.AchievementEngine
import eus.christian.myapplication.domain.engine.AchievementMetrics
import eus.christian.myapplication.domain.engine.ConsistencyEngine
import eus.christian.myapplication.domain.engine.OccurrenceInput
import eus.christian.myapplication.domain.model.SessionStatus
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class AchievementEvaluation(
    val newlyUnlocked: List<String>,
    val unlockedIds: Set<String>,
)

object AchievementEvaluator {
    suspend fun evaluate(database: AppDatabase, now: Instant, today: LocalDate): List<String> =
        evaluateAll(database, now, today).newlyUnlocked

    suspend fun evaluateAll(
        database: AppDatabase,
        now: Instant,
        today: LocalDate,
        occurrenceInputs: List<OccurrenceInput>? = null,
    ): AchievementEvaluation = coroutineScope {
        val workoutDao = database.workoutDao()
        val recoveryDao = database.recoveryDao()
        val progressDao = database.progressDao()
        val stepsDao = database.stepsDao()
        val planDao = database.planDao()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val occurrenceInputsDeferred = if (occurrenceInputs == null) {
            async {
                workoutDao.getOccurrencesBetween(LocalDate.of(2000, 1, 1), today).map {
                    OccurrenceInput(it.plannedDate, it.status, it.stepType)
                }
            }
        } else {
            null
        }
        val planCountDeferred = async { planDao.count() }
        val completedSessionsDeferred = async {
            workoutDao.countSessionsWithStatus(SessionStatus.COMPLETED)
        }
        val prCountDeferred = async { progressDao.countPrs() }
        val totalVolumeDeferred = async { workoutDao.totalVolumeKg() }
        val checkinCountDeferred = async { recoveryDao.countCheckins() }
        val stepsTodayDeferred = async { stepsDao.getDay(today)?.steps ?: 0 }
        val stepsWeekDeferred = async {
            stepsDao.sumSteps(weekStart, weekStart.plusDays(6))
        }
        val cardioCountDeferred = async { workoutDao.countCardio() }
        val cardioKmDeferred = async { workoutDao.sumCardioKm() }
        val existingDeferred = async { progressDao.getAchievements() }

        val inputs = occurrenceInputs ?: occurrenceInputsDeferred!!.await()
        val weekly = ConsistencyEngine.weekly(inputs, today)
        val monthly = ConsistencyEngine.monthly(inputs, today)
        val metrics = AchievementMetrics(
            planCount = planCountDeferred.await(),
            completedSessions = completedSessionsDeferred.await(),
            prCount = prCountDeferred.await(),
            totalVolumeKg = totalVolumeDeferred.await(),
            checkinCount = checkinCountDeferred.await(),
            stepsToday = stepsTodayDeferred.await(),
            stepsWeek = stepsWeekDeferred.await(),
            cardioCount = cardioCountDeferred.await(),
            cardioKm = cardioKmDeferred.await(),
            currentStreak = ConsistencyEngine.streak(inputs, today),
            perfectWeek = weekly.plannedElapsed >= 2 && weekly.adherencePercent == 100.0,
            consistentMonth = monthly.plannedElapsed >= 4 && (monthly.adherencePercent ?: 0.0) >= 80.0,
        )
        val eligible = AchievementEngine.evaluate(metrics)
        val existing = existingDeferred.await()
        val unlockedIds = existing.mapNotNull { state -> state.unlockedAt?.let { state.achievementId } }.toSet()
        val newlyUnlocked = eligible.filterNot { it in unlockedIds }
        newlyUnlocked.forEach { id ->
            progressDao.upsertAchievement(AchievementStateEntity(achievementId = id, unlockedAt = now))
        }
        AchievementEvaluation(
            newlyUnlocked = newlyUnlocked,
            unlockedIds = unlockedIds + newlyUnlocked,
        )
    }
}
