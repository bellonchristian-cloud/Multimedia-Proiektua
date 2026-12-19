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

object AchievementEvaluator {
    suspend fun evaluate(database: AppDatabase, now: Instant, today: LocalDate): List<String> {
        val workoutDao = database.workoutDao()
        val recoveryDao = database.recoveryDao()
        val progressDao = database.progressDao()
        val stepsDao = database.stepsDao()
        val planDao = database.planDao()

        val occurrences = workoutDao.getOccurrencesBetween(LocalDate.of(2000, 1, 1), today)
        val inputs = occurrences.map { OccurrenceInput(it.plannedDate, it.status, it.stepType) }
        val weekly = ConsistencyEngine.weekly(inputs, today)
        val monthly = ConsistencyEngine.monthly(inputs, today)
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val metrics = AchievementMetrics(
            planCount = planDao.count(),
            completedSessions = workoutDao.countSessionsWithStatus(SessionStatus.COMPLETED),
            prCount = progressDao.countPrs(),
            totalVolumeKg = workoutDao.totalVolumeKg(),
            checkinCount = recoveryDao.countCheckins(),
            stepsToday = stepsDao.getDay(today)?.steps ?: 0,
            stepsWeek = stepsDao.sumSteps(weekStart, weekStart.plusDays(6)),
            cardioCount = workoutDao.countCardio(),
            cardioKm = workoutDao.sumCardioKm(),
            currentStreak = ConsistencyEngine.streak(inputs, today),
            perfectWeek = weekly.plannedElapsed >= 2 && weekly.adherencePercent == 100.0,
            consistentMonth = monthly.plannedElapsed >= 4 && (monthly.adherencePercent ?: 0.0) >= 80.0,
        )
        val eligible = AchievementEngine.evaluate(metrics)
        val existing = progressDao.getAchievements()
        val unlockedIds = existing.mapNotNull { state -> state.unlockedAt?.let { state.achievementId } }.toSet()
        val newlyUnlocked = eligible.filterNot { it in unlockedIds }
        newlyUnlocked.forEach { id ->
            progressDao.upsertAchievement(AchievementStateEntity(achievementId = id, unlockedAt = now))
        }
        return newlyUnlocked
    }
}
