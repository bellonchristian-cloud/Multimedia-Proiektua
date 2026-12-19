package eus.christian.myapplication.domain.engine

data class AchievementMetrics(
    val planCount: Int = 0,
    val completedSessions: Int = 0,
    val prCount: Int = 0,
    val totalVolumeKg: Double = 0.0,
    val checkinCount: Int = 0,
    val stepsToday: Int = 0,
    val stepsWeek: Int = 0,
    val cardioCount: Int = 0,
    val cardioKm: Double = 0.0,
    val currentStreak: Int = 0,
    val perfectWeek: Boolean = false,
    val consistentMonth: Boolean = false,
)

object AchievementEngine {
    const val FIRST_PLAN = "first_plan"
    const val FIRST_WORKOUT = "first_workout"
    const val WORKOUTS_10 = "workouts_10"
    const val WORKOUTS_50 = "workouts_50"
    const val WORKOUTS_100 = "workouts_100"
    const val STREAK_3 = "streak_3"
    const val STREAK_12 = "streak_12"
    const val PERFECT_WEEK = "perfect_week"
    const val CONSISTENT_MONTH = "consistent_month"
    const val FIRST_PR = "first_pr"
    const val PR_10 = "pr_10"
    const val VOLUME_10T = "volume_10t"
    const val VOLUME_100T = "volume_100t"
    const val FIRST_CHECKIN = "first_checkin"
    const val CHECKIN_7 = "checkin_7"
    const val CHECKIN_30 = "checkin_30"
    const val STEPS_10K = "steps_10k"
    const val STEPS_WEEK_70K = "steps_week_70k"
    const val FIRST_CARDIO = "first_cardio"
    const val CARDIO_50KM = "cardio_50km"

    val allIds: List<String> = listOf(
        FIRST_PLAN, FIRST_WORKOUT, WORKOUTS_10, WORKOUTS_50, WORKOUTS_100,
        STREAK_3, STREAK_12, PERFECT_WEEK, CONSISTENT_MONTH,
        FIRST_PR, PR_10, VOLUME_10T, VOLUME_100T,
        FIRST_CHECKIN, CHECKIN_7, CHECKIN_30,
        STEPS_10K, STEPS_WEEK_70K, FIRST_CARDIO, CARDIO_50KM,
    )

    fun evaluate(metrics: AchievementMetrics): Set<String> = buildSet {
        if (metrics.planCount >= 1) add(FIRST_PLAN)
        if (metrics.completedSessions >= 1) add(FIRST_WORKOUT)
        if (metrics.completedSessions >= 10) add(WORKOUTS_10)
        if (metrics.completedSessions >= 50) add(WORKOUTS_50)
        if (metrics.completedSessions >= 100) add(WORKOUTS_100)
        if (metrics.currentStreak >= 3) add(STREAK_3)
        if (metrics.currentStreak >= 12) add(STREAK_12)
        if (metrics.perfectWeek) add(PERFECT_WEEK)
        if (metrics.consistentMonth) add(CONSISTENT_MONTH)
        if (metrics.prCount >= 1) add(FIRST_PR)
        if (metrics.prCount >= 10) add(PR_10)
        if (metrics.totalVolumeKg >= 10_000.0) add(VOLUME_10T)
        if (metrics.totalVolumeKg >= 100_000.0) add(VOLUME_100T)
        if (metrics.checkinCount >= 1) add(FIRST_CHECKIN)
        if (metrics.checkinCount >= 7) add(CHECKIN_7)
        if (metrics.checkinCount >= 30) add(CHECKIN_30)
        if (metrics.stepsToday >= 10_000) add(STEPS_10K)
        if (metrics.stepsWeek >= 70_000) add(STEPS_WEEK_70K)
        if (metrics.cardioCount >= 1) add(FIRST_CARDIO)
        if (metrics.cardioKm >= 50.0) add(CARDIO_50KM)
    }
}
