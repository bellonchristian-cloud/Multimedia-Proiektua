package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.domain.model.Sex

enum class StrengthLevel { BEGINNER, NOVICE, INTERMEDIATE, ADVANCED, ELITE }

enum class LiftPattern(val exerciseIds: Set<String>) {
    BENCH_PRESS(setOf("0025", "0289")),
    SQUAT(setOf("0043")),
    DEADLIFT(setOf("0032")),
    OVERHEAD_PRESS(setOf("0091")),
    PULL_UP(setOf("0652"));

    companion object {
        fun forExerciseId(exerciseId: String): LiftPattern? =
            entries.firstOrNull { exerciseId in it.exerciseIds }
    }
}

object StrengthLevelEngine {
    private val maleThresholds = mapOf(
        LiftPattern.BENCH_PRESS to listOf(0.75, 1.00, 1.50, 2.00),
        LiftPattern.SQUAT to listOf(0.75, 1.00, 1.50, 2.25),
        LiftPattern.DEADLIFT to listOf(1.00, 1.25, 1.75, 2.50),
        LiftPattern.OVERHEAD_PRESS to listOf(0.45, 0.60, 0.80, 1.00),
        LiftPattern.PULL_UP to listOf(1.00, 1.10, 1.25, 1.45),
    )

    private val femaleThresholds = mapOf(
        LiftPattern.BENCH_PRESS to listOf(0.40, 0.60, 0.90, 1.25),
        LiftPattern.SQUAT to listOf(0.50, 0.75, 1.15, 1.60),
        LiftPattern.DEADLIFT to listOf(0.65, 0.90, 1.30, 1.75),
        LiftPattern.OVERHEAD_PRESS to listOf(0.30, 0.40, 0.55, 0.70),
        LiftPattern.PULL_UP to listOf(1.00, 1.08, 1.20, 1.35),
    )

    fun levelFor(
        pattern: LiftPattern,
        estimatedOneRepMaxKg: Double,
        bodyWeightKg: Double,
        sex: Sex,
    ): StrengthLevel? {
        if (sex == Sex.UNSPECIFIED || bodyWeightKg <= 0.0 || estimatedOneRepMaxKg <= 0.0) return null
        val thresholds = when (sex) {
            Sex.MALE -> maleThresholds[pattern]
            Sex.FEMALE -> femaleThresholds[pattern]
            Sex.UNSPECIFIED -> null
        } ?: return null
        val ratio = estimatedOneRepMaxKg / bodyWeightKg
        return when {
            ratio >= thresholds[3] -> StrengthLevel.ELITE
            ratio >= thresholds[2] -> StrengthLevel.ADVANCED
            ratio >= thresholds[1] -> StrengthLevel.INTERMEDIATE
            ratio >= thresholds[0] -> StrengthLevel.NOVICE
            else -> StrengthLevel.BEGINNER
        }
    }

    fun overallLevel(levels: Collection<StrengthLevel>): StrengthLevel? {
        if (levels.isEmpty()) return null
        val average = levels.map { it.ordinal }.average()
        return StrengthLevel.entries[average.roundToIndex(StrengthLevel.entries.lastIndex)]
    }

    private fun Double.roundToIndex(maxIndex: Int): Int = kotlin.math.round(this).toInt().coerceIn(0, maxIndex)
}
