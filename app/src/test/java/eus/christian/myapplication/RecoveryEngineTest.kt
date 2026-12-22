package eus.christian.myapplication

import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.domain.engine.CheckinEngine
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.domain.model.CardioRecoveryInput
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.MuscleRecovery
import eus.christian.myapplication.domain.model.RecoverySetInput
import eus.christian.myapplication.domain.model.RecoveryStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryEngineTest {
    private val now = Instant.parse("2026-12-18T12:00:00Z")

    private fun set(
        completedAt: Instant = now,
        reps: Int? = 8,
        rir: Int? = 2,
        targetRir: Int? = null,
        isWarmup: Boolean = false,
        isPerSide: Boolean = false,
        muscleId: String = "chest",
        implication: Double = 1.0,
    ) = RecoverySetInput(completedAt, reps, rir, targetRir, isWarmup, isPerSide, muscleId, implication)

    @Test
    fun recoveryStatusThresholdsDoNotMarkNinetyPercentRecovered() {
        assertEquals(RecoveryStatus.FATIGUED, RecoveryEngine.recoveryStatus(59.9))
        assertEquals(RecoveryStatus.PARTIAL, RecoveryEngine.recoveryStatus(60.0))
        assertEquals(RecoveryStatus.PARTIAL, RecoveryEngine.recoveryStatus(85.0))
        assertEquals(RecoveryStatus.PARTIAL, RecoveryEngine.recoveryStatus(90.0))
        assertEquals(RecoveryStatus.PARTIAL, RecoveryEngine.recoveryStatus(99.4))
        assertEquals(RecoveryStatus.RECOVERED, RecoveryEngine.recoveryStatus(99.5))
        assertEquals(RecoveryStatus.RECOVERED, RecoveryEngine.recoveryStatus(100.0))
    }

    @Test
    fun emptyHistoryIsFullyRecovered() {
        val result = RecoveryEngine.computeMuscleRecovery(
            now = now,
            muscleIds = listOf("chest"),
            sets = emptyList(),
            cardio = emptyList(),
            calibrations = emptyMap(),
            context = null,
        ).getValue("chest")
        assertEquals(100.0, result.recoveryPercent, 0.001)
        assertEquals(RecoveryStatus.RECOVERED, result.status)
        assertEquals(null, result.lastTrainedAt)
    }

    @Test
    fun setLowersRecoveryAndDecaysOverTime() {
        val input = set(completedAt = now)
        val immediately = RecoveryEngine.computeMuscleRecovery(now, listOf("chest"), listOf(input), emptyList(), emptyMap(), null).getValue("chest")
        val after24h = RecoveryEngine.computeMuscleRecovery(now.plus(Duration.ofHours(24)), listOf("chest"), listOf(input), emptyList(), emptyMap(), null).getValue("chest")
        val after72h = RecoveryEngine.computeMuscleRecovery(now.plus(Duration.ofHours(72)), listOf("chest"), listOf(input), emptyList(), emptyMap(), null).getValue("chest")
        assertTrue(immediately.recoveryPercent < 100.0)
        assertTrue(after24h.recoveryPercent > immediately.recoveryPercent)
        assertTrue(after72h.recoveryPercent > after24h.recoveryPercent)
        assertEquals(now, immediately.lastTrainedAt)
    }

    @Test
    fun rirRepsWarmupAndPerSideChangeStimulus() {
        fun recovery(input: RecoverySetInput): Double = RecoveryEngine.computeMuscleRecovery(
            now, listOf("chest"), listOf(input), emptyList(), emptyMap(), null,
        ).getValue("chest").recoveryPercent

        val hard = recovery(set(rir = 0, reps = 12))
        val easy = recovery(set(rir = 4, reps = 8))
        assertTrue(hard < easy)
        assertTrue(recovery(set(isPerSide = true)) < recovery(set(isPerSide = false)))
        assertTrue(recovery(set(isWarmup = true)) > recovery(set(isWarmup = false)))
        assertTrue(recovery(set(reps = 20)) < recovery(set(reps = 4)))
    }

    @Test
    fun lowLoadNearFailureSetsCostMoreRecoveryThanHeavyLowRepSets() {
        fun recovery(input: RecoverySetInput): Double = RecoveryEngine.computeMuscleRecovery(
            now, listOf("chest"), listOf(input), emptyList(), emptyMap(), null,
        ).getValue("chest").recoveryPercent

        assertTrue(RecoveryEngine.rirFactor(0) > RecoveryEngine.rirFactor(1))
        assertTrue(RecoveryEngine.rirFactor(1) > RecoveryEngine.rirFactor(2))
        assertTrue(RecoveryEngine.repFactor(20) > RecoveryEngine.repFactor(8))
        assertTrue(RecoveryEngine.loadEffortFactor(20, 0) > 1.0)
        assertEquals(1.0, RecoveryEngine.loadEffortFactor(5, 0), 0.0001)
        assertEquals(1.0, RecoveryEngine.loadEffortFactor(20, 4), 0.0001)

        val lowLoadNearFailure = recovery(set(reps = 20, rir = 1))
        val heavyLowRep = recovery(set(reps = 5, rir = 1))
        val lowLoadFarFromFailure = recovery(set(reps = 20, rir = 4))
        assertTrue(lowLoadNearFailure < heavyLowRep)
        assertTrue(lowLoadNearFailure < lowLoadFarFromFailure)
        assertTrue(recovery(set(reps = 8, rir = 0)) < recovery(set(reps = 8, rir = 2)))
    }

    @Test
    fun contextSlowsRecovery() {
        val context = ContextLogEntity(
            localDate = LocalDate.of(2026, 12, 18),
            sleepAdequate = false,
            caloriesAdequate = false,
            createdAt = now,
            updatedAt = now,
        )
        assertEquals(0.6, RecoveryEngine.contextMultiplier(context), 0.0001)
        val input = set(completedAt = now.minus(Duration.ofHours(24)))
        val normal = RecoveryEngine.computeMuscleRecovery(now, listOf("chest"), listOf(input), emptyList(), emptyMap(), null).getValue("chest")
        val withContext = RecoveryEngine.computeMuscleRecovery(now, listOf("chest"), listOf(input), emptyList(), emptyMap(), context).getValue("chest")
        assertTrue(withContext.recoveryPercent < normal.recoveryPercent)
    }

    @Test
    fun subgroupInheritsParentRecoveryWhenItHasNoOwnFatigue() {
        val chestSet = set(muscleId = "chest")
        val states = RecoveryEngine.computeMuscleRecovery(
            now = now,
            muscleIds = listOf("chest", "upper-chest", "lower-chest"),
            sets = listOf(chestSet),
            cardio = emptyList(),
            calibrations = emptyMap(),
            context = null,
        )
        val chest = states.getValue("chest")
        val upper = states.getValue("upper-chest")
        val lower = states.getValue("lower-chest")
        assertTrue(chest.recoveryPercent < 100.0)
        assertEquals(chest.recoveryPercent, upper.recoveryPercent, 0.0001)
        assertEquals(chest.recoveryPercent, lower.recoveryPercent, 0.0001)
        assertEquals(chest.lastTrainedAt, upper.lastTrainedAt)

        val direct = RecoveryEngine.computeMuscleRecovery(
            now = now,
            muscleIds = listOf("chest", "upper-chest"),
            sets = listOf(chestSet, set(muscleId = "upper-chest", reps = 12, rir = 0)),
            cardio = emptyList(),
            calibrations = emptyMap(),
            context = null,
        )
        assertTrue(direct.getValue("upper-chest").recoveryPercent < direct.getValue("chest").recoveryPercent)
    }

    @Test
    fun defaultRecoveryCompletesInThreeDaysAndCanBeExtendedByCheckins() {
        val twoDaysAgo = set(completedAt = now.minus(Duration.ofDays(2)))
        val atTwoDays = RecoveryEngine.computeMuscleRecovery(
            now, listOf("chest"), listOf(twoDaysAgo), emptyList(), emptyMap(), null,
        ).getValue("chest")
        assertTrue(atTwoDays.recoveryPercent < 100.0)

        val threeDaysAgo = set(completedAt = now.minus(Duration.ofDays(3)))
        val atThreeDays = RecoveryEngine.computeMuscleRecovery(
            now, listOf("chest"), listOf(threeDaysAgo), emptyList(), emptyMap(), null,
        ).getValue("chest")
        assertEquals(100.0, atThreeDays.recoveryPercent, 0.001)
        assertEquals(RecoveryStatus.RECOVERED, atThreeDays.status)
        assertEquals(null, atThreeDays.lastTrainedAt)

        val extendedCalibration = mapOf(
            "chest" to eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity(
                muscleId = "chest",
                halfLifeHours = 120.0,
                stimulusScale = 1.0,
                updatedAt = now,
            ),
        )
        val extended = RecoveryEngine.computeMuscleRecovery(
            now, listOf("chest"), listOf(threeDaysAgo), emptyList(), extendedCalibration, null,
        ).getValue("chest")
        assertTrue(extended.recoveryPercent < 100.0)
        assertTrue(extended.recoveryPercent > 50.0)
    }


    @Test
    fun partCalibrationAffectsOnlyThatPartAndNotWholeGroup() {
        val input = set(muscleId = "chest")
        val base = RecoveryEngine.computeMuscleRecovery(
            now = now,
            muscleIds = listOf("chest", "upper-chest", "lower-chest"),
            sets = listOf(input),
            cardio = emptyList(),
            calibrations = emptyMap(),
            context = null,
        )
        val parentBase = base.getValue("chest").recoveryPercent
        assertTrue(parentBase < 100.0)
        assertEquals(parentBase, base.getValue("upper-chest").recoveryPercent, 0.001)
        assertEquals(parentBase, base.getValue("lower-chest").recoveryPercent, 0.001)

        val calibrations = mapOf(
            "upper-chest" to eus.christian.myapplication.core.database.entity.RecoveryCalibrationEntity(
                muscleId = "upper-chest",
                halfLifeHours = 48.0 * 1.075,
                stimulusScale = 1.075,
                updatedAt = now,
            ),
        )
        val adjusted = RecoveryEngine.computeMuscleRecovery(
            now = now,
            muscleIds = listOf("chest", "upper-chest", "lower-chest"),
            sets = listOf(input),
            cardio = emptyList(),
            calibrations = calibrations,
            context = null,
        )
        assertTrue(adjusted.getValue("upper-chest").recoveryPercent < parentBase)
        assertEquals(parentBase, adjusted.getValue("chest").recoveryPercent, 0.001)
        assertEquals(parentBase, adjusted.getValue("lower-chest").recoveryPercent, 0.001)
    }

    @Test
    fun groupRecoveryAveragesSubgroups() {
        val states = mapOf(
            "central-quad" to MuscleRecovery("central-quad", 100.0, 0.0, RecoveryStatus.RECOVERED, null),
            "inner-quad" to MuscleRecovery("inner-quad", 40.0, 60.0, RecoveryStatus.FATIGUED, now),
            "outer-quad" to MuscleRecovery("outer-quad", 100.0, 0.0, RecoveryStatus.RECOVERED, null),
        )
        val group = RecoveryEngine.groupRecovery(states, "quadriceps")
        assertTrue(group != null)
        assertEquals(80.0, group!!.recoveryPercent, 0.001)
        assertEquals(RecoveryStatus.PARTIAL, group.status)
        assertEquals(now, group.lastTrainedAt)
        assertEquals("chest", RecoveryEngine.groupIdFor("upper-chest"))
        assertEquals("quadriceps", RecoveryEngine.groupIdFor("quadriceps"))
        assertEquals("quadriceps", RecoveryEngine.groupIdFor("inner-quad"))
        assertEquals("quadriceps", RecoveryEngine.groupIdFor("central-quad"))
        assertEquals("deltoids", RecoveryEngine.groupIdFor("lateral-deltoid"))
        assertEquals("biceps", RecoveryEngine.groupIdFor("biceps"))
        assertEquals("biceps", RecoveryEngine.groupIdFor("biceps-long-head"))
        assertEquals("triceps", RecoveryEngine.groupIdFor("triceps-medial-head"))
        assertEquals("forearm", RecoveryEngine.groupIdFor("forearm-anterior"))
        assertEquals("hamstring", RecoveryEngine.groupIdFor("semitendinosus"))
        assertEquals("gluteal", RecoveryEngine.groupIdFor("gluteus-medius"))
        assertEquals("upper-back", RecoveryEngine.groupIdFor("latissimus-dorsi"))
        assertEquals("upper-back", RecoveryEngine.groupIdFor("teres-major"))
        assertEquals("upper-back", RecoveryEngine.groupIdFor("teres-minor"))
        assertEquals("upper-back", RecoveryEngine.groupIdFor("infraspinatus"))
        assertEquals("rhomboids", RecoveryEngine.groupIdFor("rhomboid-minor"))
        assertEquals("lower-back", RecoveryEngine.groupIdFor("psoas-major"))
        assertEquals("chest", RecoveryEngine.groupIdFor("pectoralis-minor"))
        assertEquals("abs", RecoveryEngine.groupIdFor("transverse-abdominis"))
        assertEquals("calves", RecoveryEngine.groupIdFor("gastrocnemius"))
        assertEquals("calves", RecoveryEngine.groupIdFor("soleus"))
        assertEquals("trapezius", RecoveryEngine.groupIdFor("middle-trapezius"))
        assertEquals(null, RecoveryEngine.groupIdFor("head"))
    }

    @Test
    fun cardioAffectsLegsButNotChest() {
        val cardio = listOf(CardioRecoveryInput(now, CardioType.RUNNING, Intensity.HIGH))
        val result = RecoveryEngine.computeMuscleRecovery(
            now, listOf("chest", "quadriceps"), emptyList(), cardio, emptyMap(), null,
        )
        assertEquals(100.0, result.getValue("chest").recoveryPercent, 0.001)
        assertTrue(result.getValue("quadriceps").recoveryPercent < 100.0)
    }

    @Test
    fun stationaryBikeUsesCyclingRecoveryDistribution() {
        assertEquals(
            RecoveryEngine.cardioDistribution(CardioType.CYCLING),
            RecoveryEngine.cardioDistribution(CardioType.STATIONARY_BIKE),
        )
    }

    @Test
    fun selectCheckinMusclesFiltersSortsAndLimits() {
        val states = listOf(
            MuscleRecovery("chest", 50.0, 50.0, RecoveryStatus.FATIGUED, now),
            MuscleRecovery("abs", 70.0, 30.0, RecoveryStatus.PARTIAL, now),
            MuscleRecovery("biceps", 30.0, 70.0, RecoveryStatus.FATIGUED, now),
            MuscleRecovery("calves", 95.0, 5.0, RecoveryStatus.RECOVERED, now),
            MuscleRecovery("triceps", 80.0, 20.0, RecoveryStatus.PARTIAL, now.minus(Duration.ofHours(10))),
        )
        val selected = RecoveryEngine.selectCheckinMuscles(states, now)
        assertEquals(3, selected.size)
        assertEquals(listOf("biceps", "chest", "abs"), selected.map { it.muscleId })
        val excluding = RecoveryEngine.selectCheckinMuscles(states, now, exclude = setOf("biceps", "chest"))
        assertEquals(listOf("abs", "triceps", "calves"), excluding.map { it.muscleId })
    }

    @Test
    fun directCalibrationUpdatesWithBoundsAndThreshold() {
        val increased = CheckinEngine.directCalibration(48.0, 1.0, predictedRecovery = 80.0, perceivedRecovery = 50.0)
        assertTrue(increased.changed)
        assertTrue(increased.halfLifeAfter > increased.halfLifeBefore)
        assertTrue(increased.stimulusScaleAfter > increased.stimulusScaleBefore)
        assertEquals(48.0 * 1.075, increased.halfLifeAfter, 0.0001)

        val decreased = CheckinEngine.directCalibration(48.0, 1.0, predictedRecovery = 60.0, perceivedRecovery = 90.0)
        assertTrue(decreased.halfLifeAfter < decreased.halfLifeBefore)

        val smallDiff = CheckinEngine.directCalibration(48.0, 1.0, 80.0, 79.5)
        assertFalse(smallDiff.changed)
        assertEquals(48.0, smallDiff.halfLifeAfter, 0.0001)

        val fineDiff = CheckinEngine.directCalibration(48.0, 1.0, 80.0, 75.0)
        assertTrue(fineDiff.changed)
        assertEquals(48.0 * (1.0 + 0.05 * 0.25), fineDiff.halfLifeAfter, 0.0001)

        // Un cambio de dirección se amortigua a la mitad para buscar un punto medio.
        val sameDirection = CheckinEngine.directCalibration(
            48.0, 1.0, predictedRecovery = 80.0, perceivedRecovery = 50.0,
            previousErrorDirection = 1,
        )
        assertEquals(48.0 * 1.075, sameDirection.halfLifeAfter, 0.0001)
        val reversal = CheckinEngine.directCalibration(
            48.0, 1.0, predictedRecovery = 50.0, perceivedRecovery = 80.0,
            previousErrorDirection = 1,
        )
        val fullReverse = CheckinEngine.directCalibration(
            48.0, 1.0, predictedRecovery = 50.0, perceivedRecovery = 80.0,
            previousErrorDirection = 0,
        )
        assertTrue(reversal.changed)
        assertTrue(reversal.halfLifeAfter > fullReverse.halfLifeAfter)
        assertEquals((48.0 + fullReverse.halfLifeAfter) / 2.0, reversal.halfLifeAfter, 0.0001)
        assertEquals(48.0 * (1.0 - 0.15 * 0.25), reversal.halfLifeAfter, 0.0001)
        assertEquals(1.0 - 0.15 * 0.10, reversal.stimulusScaleAfter, 0.0001)

        assertEquals(1, CheckinEngine.errorDirection(80.0, 50.0))
        assertEquals(-1, CheckinEngine.errorDirection(50.0, 80.0))
        assertEquals(0, CheckinEngine.errorDirection(80.0, 79.5))

        assertTrue(CheckinEngine.shouldCalibrate(isAccurate = false, reason = CheckinReason.NO_REASON))
        assertTrue(CheckinEngine.shouldCalibrate(isAccurate = false, reason = null))
        assertFalse(CheckinEngine.shouldCalibrate(isAccurate = true, reason = null))
        assertFalse(CheckinEngine.shouldCalibrate(isAccurate = false, reason = CheckinReason.SLEEP))
        assertFalse(CheckinEngine.shouldCalibrate(isAccurate = false, reason = CheckinReason.STRESS))

        val bounded = CheckinEngine.directCalibration(150.0, 1.6, 10.0, 100.0)
        assertEquals(120.0, bounded.halfLifeAfter, 0.0001)
        assertEquals(1.5, bounded.stimulusScaleAfter, 0.0001)
    }

    @Test
    fun repeatedContextAdjustsThreePercentAndMergeContextSetsFlags() {
        val adjusted = CheckinEngine.repeatedContextCalibration(48.0, 1.0, 80.0, 50.0)
        assertEquals(48.0 * 1.03, adjusted.halfLifeAfter, 0.0001)
        val down = CheckinEngine.repeatedContextCalibration(48.0, 1.0, 50.0, 80.0)
        assertEquals(48.0 * 0.97, down.halfLifeAfter, 0.0001)
        val none = CheckinEngine.repeatedContextCalibration(48.0, 1.0, 60.0, 60.0)
        assertFalse(none.changed)

        val today = LocalDate.of(2026, 12, 18)
        val first = CheckinEngine.mergeContext(null, CheckinReason.SLEEP, today, now)
        assertTrue(first.updated)
        assertEquals(false, first.context?.sleepAdequate)
        val second = CheckinEngine.mergeContext(first.context, CheckinReason.CALORIES, today, now)
        assertEquals(false, second.context?.sleepAdequate)
        assertEquals(false, second.context?.caloriesAdequate)
        val ignored = CheckinEngine.mergeContext(first.context, CheckinReason.NO_REASON, today, now)
        assertFalse(ignored.updated)
    }
}
