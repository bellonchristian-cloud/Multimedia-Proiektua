package eus.christian.myapplication

import eus.christian.myapplication.domain.engine.AchievementEngine
import eus.christian.myapplication.domain.engine.AchievementMetrics
import eus.christian.myapplication.domain.engine.ConsistencyEngine
import eus.christian.myapplication.domain.engine.E1RmFormula
import eus.christian.myapplication.domain.engine.LiftPattern
import eus.christian.myapplication.domain.engine.OccurrenceInput
import eus.christian.myapplication.domain.engine.PrCalculator
import eus.christian.myapplication.domain.engine.PredictionConfidence
import eus.christian.myapplication.domain.engine.ProgressionAction
import eus.christian.myapplication.domain.engine.ProgressionConfig
import eus.christian.myapplication.domain.engine.ProgressionEngine
import eus.christian.myapplication.domain.engine.RepPredictionEngine
import eus.christian.myapplication.domain.engine.StepBucketTracker
import eus.christian.myapplication.domain.engine.StrengthLevel
import eus.christian.myapplication.domain.engine.StrengthLevelEngine
import eus.christian.myapplication.domain.engine.WorkingSetInput
import eus.christian.myapplication.domain.engine.CalendarDayMark
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.domain.model.StepType
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3EnginesTest {
    private val config = ProgressionConfig(repMin = 8, repMax = 12, targetRir = 2, incrementKg = 2.5)

    @Test
    fun doubleProgressionIncreasesWeightWhenAllSetsHitTop() {
        val sets = listOf(
            WorkingSetInput(12, 1, 60.0),
            WorkingSetInput(12, 2, 60.0),
            WorkingSetInput(12, 2, 60.0),
        )
        val result = ProgressionEngine.suggest(config, sets, plannedWorkingSets = 3)
        assertEquals(ProgressionAction.INCREASE_WEIGHT, result.action)
        assertEquals(62.5, result.suggestedWeightKg!!, 0.001)
        assertEquals(8, result.suggestedRepsMin)
        assertEquals(9, result.suggestedRepsMax)
    }

    @Test
    fun doubleProgressionKeepsLoadAndIncrementsRepsWhenBelowTop() {
        val sets = listOf(
            WorkingSetInput(9, 2, 60.0),
            WorkingSetInput(10, 2, 60.0),
        )
        val result = ProgressionEngine.suggest(config, sets, plannedWorkingSets = 2)
        assertEquals(ProgressionAction.KEEP_LOAD_INCREMENT_REPS, result.action)
        assertEquals(60.0, result.suggestedWeightKg!!, 0.001)
        assertEquals(10, result.suggestedRepsMin)
        assertEquals(11, result.suggestedRepsMax)
    }

    @Test
    fun partialSessionDoesNotIncreaseWeight() {
        val sets = listOf(WorkingSetInput(12, 2, 60.0), WorkingSetInput(12, 2, 60.0))
        val result = ProgressionEngine.suggest(config, sets, plannedWorkingSets = 3)
        assertEquals(ProgressionAction.KEEP_LOAD_HOLD, result.action)
        assertEquals(60.0, result.suggestedWeightKg!!, 0.001)
    }

    @Test
    fun pauseMaintainsLoad() {
        val sets = listOf(WorkingSetInput(12, 2, 60.0))
        val result = ProgressionEngine.suggest(config, sets, plannedWorkingSets = 1, daysSinceLastSession = 20)
        assertEquals(ProgressionAction.MAINTAIN_AFTER_PAUSE, result.action)
        assertEquals(60.0, result.suggestedWeightKg!!, 0.001)
    }

    @Test
    fun predictionAdjustsForLowRecoveryAndConfidence() {
        val sets = listOf(WorkingSetInput(10, 2, 80.0), WorkingSetInput(10, 2, 80.0))
        val high = RepPredictionEngine.predict(config, sets, 2, 2, recoveryPercent = 90.0, recentSessionsWithData = 3)
        assertEquals(PredictionConfidence.HIGH, high.confidence)
        assertEquals(80.0, high.suggestedWeightKg!!, 0.001)
        assertFalse(high.usesRecoveryWarning)

        val warning = RepPredictionEngine.predict(config, sets, 2, 2, recoveryPercent = 55.0, recentSessionsWithData = 1)
        assertTrue(warning.usesRecoveryWarning)
        assertEquals(PredictionConfidence.MEDIUM, warning.confidence)

        val light = RepPredictionEngine.predict(config, sets, 2, 2, recoveryPercent = 30.0, recentSessionsWithData = 0)
        assertTrue(light.usesLightWarning)
        assertEquals(PredictionConfidence.LOW, light.confidence)
        assertEquals(72.0, light.suggestedWeightKg!!, 0.001)
    }

    @Test
    fun prCalculatorUsesEpleyAndBrzyckiWithRir() {
        assertEquals(100.0, PrCalculator.estimatedOneRepMax(100.0, 1, null)!!, 0.001)
        assertEquals(120.0, PrCalculator.estimatedOneRepMax(100.0, 5, 1, E1RmFormula.EPLEY)!!, 0.001)
        assertNull(PrCalculator.estimatedOneRepMax(100.0, 13, 0))
        assertNull(PrCalculator.estimatedOneRepMax(0.0, 5, 0))
        val brzycki = PrCalculator.estimatedOneRepMax(100.0, 10, null, E1RmFormula.BRZYCKI)!!
        assertEquals(100.0 * 36.0 / 27.0, brzycki, 0.001)
    }

    @Test
    fun strengthLevelsUseSexBodyweightAndBounds() {
        assertEquals(StrengthLevel.INTERMEDIATE, StrengthLevelEngine.levelFor(LiftPattern.BENCH_PRESS, 100.0, 80.0, Sex.MALE))
        assertEquals(StrengthLevel.ELITE, StrengthLevelEngine.levelFor(LiftPattern.DEADLIFT, 250.0, 80.0, Sex.MALE))
        assertEquals(StrengthLevel.NOVICE, StrengthLevelEngine.levelFor(LiftPattern.BENCH_PRESS, 40.0, 80.0, Sex.FEMALE))
        assertNull(StrengthLevelEngine.levelFor(LiftPattern.SQUAT, 100.0, 80.0, Sex.UNSPECIFIED))
        assertNull(StrengthLevelEngine.levelFor(LiftPattern.SQUAT, 100.0, 0.0, Sex.MALE))
        assertEquals(LiftPattern.BENCH_PRESS, LiftPattern.forExerciseId("0025"))
        assertEquals(LiftPattern.PULL_UP, LiftPattern.forExerciseId("0652"))
        assertNull(LiftPattern.forExerciseId("unknown"))
        assertEquals(StrengthLevel.INTERMEDIATE, StrengthLevelEngine.overallLevel(listOf(StrengthLevel.NOVICE, StrengthLevel.INTERMEDIATE, StrengthLevel.ADVANCED)))
    }

    @Test
    fun consistencyTreatsJustifiedSkipsAsNeutralAndComputesStreak() {
        val today = LocalDate.of(2026, 12, 18)
        val occurrences = listOf(
            OccurrenceInput(LocalDate.of(2026, 12, 14), OccurrenceStatus.COMPLETED, StepType.WORKOUT),
            OccurrenceInput(LocalDate.of(2026, 12, 15), OccurrenceStatus.REST, StepType.REST),
            OccurrenceInput(LocalDate.of(2026, 12, 16), OccurrenceStatus.SKIPPED_JUSTIFIED, StepType.WORKOUT),
            OccurrenceInput(LocalDate.of(2026, 12, 17), OccurrenceStatus.COMPLETED, StepType.WORKOUT),
            OccurrenceInput(LocalDate.of(2026, 12, 18), OccurrenceStatus.PLANNED, StepType.WORKOUT),
        )
        val weekly = ConsistencyEngine.weekly(occurrences, today)
        assertEquals(4, weekly.plannedElapsed)
        assertEquals(2, weekly.completed)
        assertEquals(1, weekly.justified)
        assertEquals(66.666, weekly.adherencePercent!!, 0.01)
        assertEquals(3, ConsistencyEngine.streak(occurrences, today))

        val withUnjustified = occurrences + OccurrenceInput(LocalDate.of(2026, 12, 18), OccurrenceStatus.SKIPPED_UNJUSTIFIED, StepType.WORKOUT)
        val weekly2 = ConsistencyEngine.weekly(withUnjustified, today)
        assertEquals(5, weekly2.plannedElapsed)
        assertEquals(50.0, weekly2.adherencePercent!!, 0.01)
        val marks = ConsistencyEngine.calendarMarks(occurrences, YearMonth.of(2026, 12), today)
        assertEquals(CalendarDayMark.COMPLETED, marks[LocalDate.of(2026, 12, 14)])
        assertEquals(CalendarDayMark.JUSTIFIED, marks[LocalDate.of(2026, 12, 16)])
        assertEquals(CalendarDayMark.REST, marks[LocalDate.of(2026, 12, 15)])
    }

    @Test
    fun consistencyCanTargetAnotherMonthAndExposeSingleDayMarks() {
        val today = LocalDate.of(2026, 12, 18)
        val occurrences = listOf(
            OccurrenceInput(LocalDate.of(2026, 11, 10), OccurrenceStatus.COMPLETED, StepType.WORKOUT),
            OccurrenceInput(LocalDate.of(2026, 11, 12), OccurrenceStatus.SKIPPED_JUSTIFIED, StepType.WORKOUT),
            OccurrenceInput(LocalDate.of(2026, 11, 15), OccurrenceStatus.REST, StepType.REST),
            OccurrenceInput(LocalDate.of(2026, 12, 14), OccurrenceStatus.COMPLETED, StepType.WORKOUT),
        )
        val november = ConsistencyEngine.monthly(occurrences, today, YearMonth.of(2026, 11))
        assertEquals(2, november.plannedElapsed)
        assertEquals(1, november.completed)
        assertEquals(1, november.justified)
        assertEquals(100.0, november.adherencePercent!!, 0.01)
        assertEquals(CalendarDayMark.COMPLETED, ConsistencyEngine.dayMark(occurrences, LocalDate.of(2026, 11, 10)))
        assertEquals(CalendarDayMark.JUSTIFIED, ConsistencyEngine.dayMark(occurrences, LocalDate.of(2026, 11, 12)))
        assertEquals(CalendarDayMark.REST, ConsistencyEngine.dayMark(occurrences, LocalDate.of(2026, 11, 15)))
        assertEquals(CalendarDayMark.NONE, ConsistencyEngine.dayMark(occurrences, LocalDate.of(2026, 11, 11)))
    }

    @Test
    fun achievementEngineUnlocksByMetrics() {
        val initial = AchievementEngine.evaluate(AchievementMetrics())
        assertTrue(initial.isEmpty())
        val unlocked = AchievementEngine.evaluate(
            AchievementMetrics(
                planCount = 1,
                completedSessions = 10,
                prCount = 1,
                totalVolumeKg = 10_500.0,
                checkinCount = 7,
                stepsToday = 12_000,
                stepsWeek = 71_000,
                cardioCount = 1,
                cardioKm = 50.0,
                currentStreak = 3,
                perfectWeek = true,
            ),
        )
        assertTrue(AchievementEngine.FIRST_PLAN in unlocked)
        assertTrue(AchievementEngine.WORKOUTS_10 in unlocked)
        assertFalse(AchievementEngine.WORKOUTS_50 in unlocked)
        assertTrue(AchievementEngine.CARDIO_50KM in unlocked)
        assertTrue(AchievementEngine.CHECKIN_7 in unlocked)
        assertTrue(AchievementEngine.STEPS_WEEK_70K in unlocked)
    }

    @Test
    fun stepTrackerHandlesDeltaDayChangeAndReboot() {
        val day1 = LocalDate.of(2026, 12, 18)
        val day2 = day1.plusDays(1)
        val init = StepBucketTracker.update(null, 1000, day1)
        assertEquals(0, init.state.stepsToday)
        val first = StepBucketTracker.update(init.state, 1040, day1)
        assertEquals(40, first.state.stepsToday)
        val reboot = StepBucketTracker.update(first.state, 10, day1)
        assertEquals(40, reboot.state.stepsToday)
        val afterReboot = StepBucketTracker.update(reboot.state, 25, day1)
        assertEquals(55, afterReboot.state.stepsToday)
        val nextDay = StepBucketTracker.update(afterReboot.state, 900, day2)
        assertEquals(0, nextDay.state.stepsToday)
        assertEquals(day1, nextDay.previousDay)
        assertEquals(55, nextDay.previousSteps)
    }
}
