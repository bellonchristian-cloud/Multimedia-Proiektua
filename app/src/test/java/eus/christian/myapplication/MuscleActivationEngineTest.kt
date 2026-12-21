package eus.christian.myapplication

import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.engine.MuscleVolumeEngine
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.RecoverySetInput
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleActivationEngineTest {
    private val now = Instant.parse("2026-12-18T12:00:00Z")

    private fun muscle(id: String, role: ExerciseRole, coefficient: Double) =
        ExerciseMuscleEntity(exerciseId = "test", muscleId = id, role = role, coefficient = coefficient)

    private fun context(name: String) = ExerciseActivationContext(nameOriginal = name)

    private val benchMuscles = listOf(
        muscle("chest", ExerciseRole.PRIMARY, 1.0),
        muscle("triceps", ExerciseRole.SECONDARY, 0.5),
        muscle("deltoids", ExerciseRole.SECONDARY, 0.5),
    )
    private val inclineBenchMuscles = listOf(
        muscle("chest", ExerciseRole.PRIMARY, 1.0),
        muscle("deltoids", ExerciseRole.SECONDARY, 0.5),
        muscle("triceps", ExerciseRole.SECONDARY, 0.5),
    )
    private val declineBenchMuscles = benchMuscles
    private val tricepsPushdownMuscles = listOf(
        muscle("triceps", ExerciseRole.PRIMARY, 1.0),
        muscle("forearm", ExerciseRole.SECONDARY, 0.5),
    )

    private fun stimulus(name: String, muscles: List<ExerciseMuscleEntity>): Map<String, Double> =
        MuscleActivationEngine.parts(context(name), muscles).associate { it.muscleId to it.stimulus }

    private fun recoveryStimulus(name: String, muscles: List<ExerciseMuscleEntity>): Map<String, Double> =
        MuscleActivationEngine.recoveryStimuli(context(name), muscles).associate { it.muscleId to it.implication }

    private fun coarseStimulus(name: String, muscles: List<ExerciseMuscleEntity>): Map<String, Double> =
        MuscleActivationEngine.parts(context(name), muscles)
            .groupBy { it.coarseMuscleId }
            .mapValues { (_, items) -> items.sumOf { it.stimulus } }

    @Test
    fun benchVariationsDistributeChestAndShoulderDominance() {
        val flat = stimulus("barbell bench press", benchMuscles)
        val incline = stimulus("barbell incline bench press", inclineBenchMuscles)
        val decline = stimulus("barbell decline bench press", declineBenchMuscles)

        assertTrue(flat.getValue("upper-chest") < flat.getValue("lower-chest"))
        assertEquals(1.0, flat.getValue("upper-chest") + flat.getValue("lower-chest"), 0.0001)

        assertTrue(incline.getValue("upper-chest") > flat.getValue("upper-chest"))
        assertTrue(incline.getValue("lower-chest") < flat.getValue("lower-chest"))
        assertTrue(incline.getValue("upper-chest") > incline.getValue("lower-chest"))
        assertEquals(1.0, incline.getValue("upper-chest") + incline.getValue("lower-chest"), 0.0001)

        assertTrue(decline.getValue("lower-chest") > incline.getValue("lower-chest"))
        assertTrue(decline.getValue("lower-chest") > decline.getValue("upper-chest"))

        val flatFrontDelt = flat.getValue("front-deltoid")
        val inclineFrontDelt = incline.getValue("front-deltoid")
        val declineFrontDelt = decline.getValue("front-deltoid")
        assertTrue(inclineFrontDelt > flatFrontDelt)
        assertTrue(flatFrontDelt > declineFrontDelt)
        assertTrue(inclineFrontDelt > flatFrontDelt * 1.25)
    }

    @Test
    fun benchAnteriorDeltoidAndTricepsAreSecondarySynergists() {
        val parts = MuscleActivationEngine.parts(context("barbell bench press"), benchMuscles)
        val byId = parts.associateBy { it.muscleId }
        val frontDeltoid = byId.getValue("front-deltoid")
        val tricepsParts = parts.filter { it.coarseMuscleId == "triceps" }
        val tricepsStimulus = tricepsParts.sumOf { it.stimulus }
        val lowerChest = byId.getValue("lower-chest")
        assertEquals(ExerciseRole.SECONDARY, frontDeltoid.role)
        assertTrue(tricepsParts.isNotEmpty())
        assertTrue(tricepsParts.all { it.role == ExerciseRole.SECONDARY })
        // El deltoides anterior recibe un estímulo apreciable (≈31% del pecho
        // inferior y ≈66% del tríceps), no un residual de estabilizador.
        assertTrue(frontDeltoid.stimulus > lowerChest.stimulus * 0.25)
        assertTrue(frontDeltoid.stimulus > tricepsStimulus * 0.60)

        val inclineParts = MuscleActivationEngine.parts(
            context("barbell incline bench press"),
            inclineBenchMuscles,
        )
        val inclineTriceps = inclineParts.filter { it.coarseMuscleId == "triceps" }
        assertEquals(ExerciseRole.SECONDARY, inclineTriceps.first().role)
        assertEquals(ExerciseRole.SECONDARY, inclineParts.associateBy { it.muscleId }.getValue("front-deltoid").role)
        assertTrue(
            inclineParts.associateBy { it.muscleId }.getValue("front-deltoid").stimulus >
                lowerChest.stimulus * 0.25,
        )
    }

    @Test
    fun deltoidSubpartsFollowMovementPattern() {
        val bench = stimulus("barbell bench press", benchMuscles)
        assertTrue(bench.getValue("front-deltoid") > bench.getValue("lateral-deltoid"))
        assertTrue(bench.getValue("lateral-deltoid") > bench.getValue("rear-deltoid"))

        val reverseBench = stimulus("barbell reverse grip bench press", benchMuscles)
        assertTrue(reverseBench.getValue("front-deltoid") > reverseBench.getValue("rear-deltoid"))

        val overhead = stimulus(
            "barbell overhead press",
            listOf(muscle("deltoids", ExerciseRole.PRIMARY, 1.0), muscle("triceps", ExerciseRole.SECONDARY, 0.5)),
        )
        assertTrue(overhead.getValue("lateral-deltoid") > overhead.getValue("front-deltoid"))
        assertTrue(overhead.getValue("front-deltoid") > overhead.getValue("rear-deltoid"))
    }

    @Test
    fun lowerBodyCompoundStimulusBoostsCoMovers() {
        val squatMuscles = listOf(
            muscle("gluteal", ExerciseRole.PRIMARY, 1.0),
            muscle("quadriceps", ExerciseRole.SECONDARY, 0.5),
            muscle("hamstring", ExerciseRole.SECONDARY, 0.5),
            muscle("calves", ExerciseRole.STABILIZER, 0.25),
        )
        val squat = recoveryStimulus("barbell full squat", squatMuscles)
        assertTrue(squat.getValue("quadriceps") > squat.getValue("hamstring"))
        assertTrue(squat.getValue("quadriceps") > squat.getValue("gluteal") * 0.6)
        assertTrue(squat.getValue("hamstring") > squat.getValue("calves") * 2.5)

        val deadliftMuscles = listOf(
            muscle("gluteal", ExerciseRole.PRIMARY, 1.0),
            muscle("hamstring", ExerciseRole.SECONDARY, 0.5),
            muscle("quadriceps", ExerciseRole.SECONDARY, 0.5),
            muscle("lower-back", ExerciseRole.STABILIZER, 0.25),
        )
        val deadlift = recoveryStimulus("barbell deadlift", deadliftMuscles)
        assertTrue(deadlift.getValue("hamstring") > deadlift.getValue("lower-back") * 3.0)
        assertTrue(deadlift.getValue("quadriceps") > deadlift.getValue("lower-back") * 3.0)
    }

    @Test
    fun tricepsInBenchIsLessStimulatedThanTricepsExtension() {
        val bench = coarseStimulus("barbell bench press", benchMuscles)
        val pushdown = coarseStimulus("cable pushdown", tricepsPushdownMuscles)
        assertTrue(bench.getValue("triceps") < pushdown.getValue("triceps"))
        assertTrue(bench.getValue("triceps") > 0.0)
        assertEquals(pushdown.getValue("triceps"), 1.0, 0.0001)
    }

    @Test
    fun deltoidAndLowerBodyPartsFollowExercisePattern() {
        val lateralRaise = stimulus(
            "dumbbell lateral raise",
            listOf(muscle("deltoids", ExerciseRole.PRIMARY, 1.0)),
        )
        assertTrue(lateralRaise.getValue("lateral-deltoid") > lateralRaise.getValue("front-deltoid"))
        assertTrue(lateralRaise.getValue("lateral-deltoid") > lateralRaise.getValue("rear-deltoid"))

        val reverseFly = stimulus(
            "dumbbell reverse fly",
            listOf(muscle("deltoids", ExerciseRole.PRIMARY, 1.0)),
        )
        assertTrue(reverseFly.getValue("rear-deltoid") > reverseFly.getValue("lateral-deltoid"))

        val legExtension = stimulus(
            "lever leg extension",
            listOf(muscle("quadriceps", ExerciseRole.PRIMARY, 1.0)),
        )
        assertEquals(1.0, legExtension.values.sum(), 0.0001)
        assertTrue(legExtension.getValue("inner-quad") > legExtension.getValue("outer-quad"))

        val hangingLegRaise = stimulus(
            "hanging leg raise",
            listOf(muscle("abs", ExerciseRole.PRIMARY, 1.0)),
        )
        assertTrue(hangingLegRaise.getValue("lower-abs") > hangingLegRaise.getValue("upper-abs"))
    }

    @Test
    fun recoveryStimuliIncludePartsAndParentGroupWithoutDuplicates() {
        val stimuli = MuscleActivationEngine.recoveryStimuli(context("barbell bench press"), benchMuscles)
            .associate { it.muscleId to it.implication }
        assertEquals(1.0, stimuli.getValue("chest"), 0.0001)
        assertEquals(
            stimuli.getValue("upper-chest") + stimuli.getValue("lower-chest"),
            stimuli.getValue("chest"),
            0.0001,
        )
        assertTrue(stimuli.containsKey("front-deltoid"))
        assertTrue(stimuli.containsKey("lateral-deltoid"))
        assertTrue(stimuli.containsKey("rear-deltoid"))
        assertEquals(1, stimuli.keys.count { it == "triceps" })
        val tricepsHeadSum = listOf(
            "triceps-long-head", "triceps-lateral-head", "triceps-medial-head",
        ).sumOf { stimuli.getValue(it) }
        assertEquals(stimuli.getValue("triceps"), tricepsHeadSum, 0.0001)
        assertTrue(stimuli.containsKey("triceps-long-head"))
        assertTrue(stimuli.containsKey("triceps-lateral-head"))
        assertTrue(stimuli.containsKey("triceps-medial-head"))
    }

    @Test
    fun recoveryUsesPartDominanceAndSynergistDifference() {
        fun inputs(name: String, muscles: List<ExerciseMuscleEntity>): List<RecoverySetInput> =
            MuscleActivationEngine.recoveryStimuli(context(name), muscles).map {
                RecoverySetInput(
                    completedAt = now,
                    reps = 8,
                    rir = 2,
                    targetRir = null,
                    isWarmup = false,
                    isPerSide = false,
                    muscleId = it.muscleId,
                    implication = it.implication,
                )
            }

        val muscleIds = listOf("upper-chest", "lower-chest", "triceps", "front-deltoid")
        val flat = RecoveryEngine.computeMuscleRecovery(
            now, muscleIds, inputs("barbell bench press", benchMuscles), emptyList(), emptyMap(), null,
        )
        val incline = RecoveryEngine.computeMuscleRecovery(
            now, muscleIds, inputs("barbell incline bench press", inclineBenchMuscles), emptyList(), emptyMap(), null,
        )
        val extension = RecoveryEngine.computeMuscleRecovery(
            now, muscleIds, inputs("cable pushdown", tricepsPushdownMuscles), emptyList(), emptyMap(), null,
        )
        assertTrue(incline.getValue("upper-chest").recoveryPercent < flat.getValue("upper-chest").recoveryPercent)
        assertTrue(incline.getValue("lower-chest").recoveryPercent > flat.getValue("lower-chest").recoveryPercent)
        assertTrue(incline.getValue("front-deltoid").recoveryPercent < flat.getValue("front-deltoid").recoveryPercent)
        assertTrue(flat.getValue("triceps").recoveryPercent > extension.getValue("triceps").recoveryPercent)
    }

    @Test
    fun volumeByPartUsesTheSameWeightedShares() {
        val flatShares = MuscleActivationEngine.volumeShares(context("barbell bench press"), benchMuscles)
        val inclineShares = MuscleActivationEngine.volumeShares(context("barbell incline bench press"), inclineBenchMuscles)
        val sets = listOf(MuscleVolumeEngine.VolumeSet("bench", weightKg = 100.0, reps = 10, isPerSide = false))
        val flatVolume = MuscleVolumeEngine.aggregate(sets, mapOf("bench" to flatShares))
        val inclineVolume = MuscleVolumeEngine.aggregate(sets, mapOf("bench" to inclineShares))
        assertTrue(flatVolume.getValue("upper-chest") < flatVolume.getValue("lower-chest"))
        assertTrue(inclineVolume.getValue("upper-chest") > flatVolume.getValue("upper-chest"))
        assertTrue(inclineVolume.getValue("upper-chest") > inclineVolume.getValue("lower-chest"))
        val tricepsVolume = listOf(
            "triceps-long-head", "triceps-lateral-head", "triceps-medial-head",
        ).sumOf { flatVolume.getValue(it) }
        assertTrue(tricepsVolume < 350.0)
        assertTrue(flatVolume.getValue("front-deltoid") > 150.0)
        assertEquals(1000.0, flatVolume.getValue("upper-chest") + flatVolume.getValue("lower-chest"), 0.0001)
    }

    @Test
    fun bicepsHeadsAndAnteriorCompartmentFollowExercisePattern() {
        val curls = listOf(muscle("biceps", ExerciseRole.PRIMARY, 1.0))
        val overhead = stimulus("barbell overhead biceps curl", curls)
        val hammer = stimulus("dumbbell hammer curl", curls)
        val chinUp = stimulus("chin-up", curls)
        assertEquals(1.0, overhead.values.sum(), 0.0001)
        assertEquals(1.0, hammer.values.sum(), 0.0001)
        assertTrue(overhead.getValue("biceps-long-head") > overhead.getValue("biceps-short-head"))
        assertTrue(hammer.getValue("brachialis") > overhead.getValue("brachialis"))
        assertTrue(chinUp.getValue("coracobrachialis") > overhead.getValue("coracobrachialis"))
    }

    @Test
    fun tricepsHeadsFollowElbowAndShoulderPattern() {
        val triceps = listOf(muscle("triceps", ExerciseRole.PRIMARY, 1.0))
        val overhead = stimulus("dumbbell overhead triceps extension", triceps)
        val pushdown = stimulus("cable pushdown", triceps)
        val dip = stimulus("triceps dip", triceps)
        assertTrue(overhead.getValue("triceps-long-head") > overhead.getValue("triceps-lateral-head"))
        assertTrue(pushdown.getValue("triceps-lateral-head") > pushdown.getValue("triceps-long-head"))
        assertTrue(dip.getValue("triceps-medial-head") > dip.getValue("triceps-long-head"))
        assertEquals(1.0, overhead.values.sum(), 0.0001)
        assertEquals(1.0, pushdown.values.sum(), 0.0001)
    }

    @Test
    fun gradedCoefficientsDifferentiateMusclePartsAndSynergists() {
        val tricepsHeads = listOf(
            muscle("triceps-long-head", ExerciseRole.PRIMARY, 1.0),
            muscle("triceps-lateral-head", ExerciseRole.PRIMARY, 0.75),
            muscle("triceps-medial-head", ExerciseRole.PRIMARY, 0.65),
        )
        val triceps = stimulus("barbell lying triceps extension", tricepsHeads)
        assertEquals(3, triceps.values.map { it }.toSet().size)
        assertEquals(1.0, triceps.getValue("triceps-long-head"), 0.0001)
        assertTrue(triceps.getValue("triceps-long-head") > triceps.getValue("triceps-lateral-head"))
        assertTrue(triceps.getValue("triceps-lateral-head") > triceps.getValue("triceps-medial-head"))

        val mixed = listOf(
            muscle("chest", ExerciseRole.PRIMARY, 1.0),
            muscle("front-deltoid", ExerciseRole.SECONDARY, 0.60),
            muscle("triceps-long-head", ExerciseRole.SECONDARY, 0.45),
            muscle("teres-minor", ExerciseRole.STABILIZER, 0.20),
            muscle("rotator-cuff", ExerciseRole.STABILIZER, 0.10),
        )
        val parts = stimulus("barbell bench press", mixed)
        assertTrue(parts.getValue("front-deltoid") > parts.getValue("triceps-long-head"))
        assertTrue(parts.getValue("teres-minor") > parts.getValue("rotator-cuff"))
        assertEquals(6, parts.size)
        assertEquals(parts.size, parts.values.toSet().size)
    }

    @Test
    fun displayPartsNormalizeCoarseGroupsForExerciseDetail() {
        val muscles = listOf(
            muscle("quadriceps", ExerciseRole.PRIMARY, 1.0),
            muscle("gluteus-maximus", ExerciseRole.SECONDARY, 0.55),
            muscle("erector-spinae", ExerciseRole.STABILIZER, 0.20),
        )
        val raw = MuscleActivationEngine.parts(context("barbell squat"), muscles).associateBy { it.muscleId }
        val display = MuscleActivationEngine.displayParts(context("barbell squat"), muscles)
            .associateBy { it.muscleId }
        assertTrue(raw.getValue("central-quad").stimulus < 0.5)
        assertEquals(1.0, display.getValue("central-quad").stimulus, 0.0001)
        assertTrue(display.getValue("central-quad").stimulus > display.getValue("outer-quad").stimulus)
        assertTrue(display.getValue("outer-quad").stimulus > display.getValue("inner-quad").stimulus)
        assertTrue(display.getValue("central-quad").stimulus > display.getValue("gluteus-maximus").stimulus)
        assertTrue(display.getValue("gluteus-maximus").stimulus > display.getValue("inner-quad").stimulus)

        val leafTriceps = listOf(
            muscle("triceps-long-head", ExerciseRole.PRIMARY, 1.0),
            muscle("triceps-lateral-head", ExerciseRole.PRIMARY, 0.75),
        )
        val leafRaw = MuscleActivationEngine.parts(context("cable pushdown"), leafTriceps)
        val leafDisplay = MuscleActivationEngine.displayParts(context("cable pushdown"), leafTriceps)
        assertEquals(leafRaw, leafDisplay)
    }

    @Test
    fun singleChestLeafRedistributesWithChestPattern() {
        val inclineLeaf = listOf(muscle("upper-chest", ExerciseRole.PRIMARY, 1.0))
        val incline = stimulus("barbell incline bench press", inclineLeaf)
        assertEquals(0.72, incline.getValue("upper-chest"), 0.0001)
        assertEquals(0.28, incline.getValue("lower-chest"), 0.0001)
        assertEquals(1.0, incline.getValue("upper-chest") + incline.getValue("lower-chest"), 0.0001)

        val declineLeaf = listOf(muscle("lower-chest", ExerciseRole.PRIMARY, 1.0))
        val decline = stimulus("barbell decline bench press", declineLeaf)
        assertEquals(0.22, decline.getValue("upper-chest"), 0.0001)
        assertEquals(0.78, decline.getValue("lower-chest"), 0.0001)

        // Si ya están ambas partes explícitas no se redistribuye ni duplica.
        val both = listOf(
            muscle("upper-chest", ExerciseRole.PRIMARY, 1.0),
            muscle("lower-chest", ExerciseRole.SECONDARY, 0.5),
        )
        val bothStimulus = stimulus("barbell incline bench press", both)
        assertEquals(1.0, bothStimulus.getValue("upper-chest"), 0.0001)
        assertEquals(0.35, bothStimulus.getValue("lower-chest"), 0.0001)

        val absLeaf = listOf(muscle("lower-abs", ExerciseRole.PRIMARY, 0.9))
        val hangingLegRaise = stimulus("hanging leg raise", absLeaf)
        assertEquals(0.9 * 0.38, hangingLegRaise.getValue("upper-abs"), 0.0001)
        assertEquals(0.9 * 0.62, hangingLegRaise.getValue("lower-abs"), 0.0001)
        assertEquals(0.9, hangingLegRaise.values.sum(), 0.0001)

        val quadLeaf = listOf(muscle("central-quad", ExerciseRole.SECONDARY, 0.45))
        val balanceBoard = stimulus("balance board", quadLeaf)
        assertEquals(3, balanceBoard.size)
        assertEquals(0.45 * 0.7, balanceBoard.values.sum(), 0.0001)
        assertEquals(0.45 * 0.7 * 0.40, balanceBoard.getValue("central-quad"), 0.0001)
    }

    @Test
    fun forearmCompartmentsFollowWristAndGripPattern() {
        val forearm = listOf(muscle("forearm", ExerciseRole.PRIMARY, 1.0))
        val wristCurl = stimulus("barbell wrist curl", forearm)
        val wristExtension = stimulus("dumbbell wrist extension", forearm)
        val hammer = stimulus("dumbbell hammer curl", forearm)
        assertTrue(wristCurl.getValue("forearm-anterior") > wristCurl.getValue("forearm-posterior"))
        assertTrue(wristExtension.getValue("forearm-posterior") > wristExtension.getValue("forearm-anterior"))
        assertTrue(hammer.getValue("forearm-lateral") > hammer.getValue("forearm-anterior"))
        assertEquals(1.0, wristCurl.values.sum(), 0.0001)
        assertEquals(1.0, wristExtension.values.sum(), 0.0001)
    }

    @Test
    fun hamstringAndGlutealSubpartsFollowHingeAndAbductionPattern() {
        val hamstring = listOf(muscle("hamstring", ExerciseRole.PRIMARY, 1.0))
        val rdl = stimulus("barbell romanian deadlift", hamstring)
        val legCurl = stimulus("lever seated leg curl", hamstring)
        assertTrue(rdl.getValue("biceps-femoris-long-head") > rdl.getValue("biceps-femoris-short-head"))
        assertTrue(legCurl.getValue("biceps-femoris-short-head") > rdl.getValue("biceps-femoris-short-head"))
        assertEquals(1.0, rdl.values.sum(), 0.0001)

        val gluteal = listOf(muscle("gluteal", ExerciseRole.PRIMARY, 1.0))
        val hipThrust = stimulus("barbell hip thrust", gluteal)
        val abduction = stimulus("resistance band seated hip abduction", gluteal)
        assertTrue(hipThrust.getValue("gluteus-maximus") > hipThrust.getValue("gluteus-medius"))
        assertTrue(abduction.getValue("gluteus-medius") > abduction.getValue("gluteus-maximus"))
        assertTrue(abduction.getValue("gluteus-minimus") > 0.0)
        assertEquals(1.0, hipThrust.values.sum(), 0.0001)
    }

    @Test
    fun backSubpartsFollowPulloverExtensionAndLateralPattern() {
        val upper = listOf(muscle("upper-back", ExerciseRole.PRIMARY, 1.0))
        val pullover = stimulus("barbell pullover", upper)
        val latPulldown = stimulus("cable lat pulldown", upper)
        assertTrue(pullover.getValue("teres-major") > latPulldown.getValue("teres-major"))
        assertTrue(pullover.getValue("latissimus-dorsi") > 0.0)
        assertEquals(1.0, pullover.values.sum(), 0.0001)

        val rhomboids = listOf(muscle("rhomboids", ExerciseRole.SECONDARY, 0.5))
        val rowPull = stimulus("barbell row", rhomboids)
        assertTrue(rowPull.getValue("rhomboid-major") > rowPull.getValue("rhomboid-minor"))
        val cuff = stimulus("cable external rotation", listOf(muscle("teres-minor", ExerciseRole.PRIMARY, 1.0)))
        assertEquals(1.0, cuff.getValue("teres-minor"), 0.0001)

        val lowerBack = listOf(muscle("lower-back", ExerciseRole.SECONDARY, 0.5))
        val sideBend = stimulus("dumbbell side bend", lowerBack)
        val extension = stimulus("hyperextension", lowerBack)
        val legRaise = stimulus("hanging leg raise", lowerBack)
        assertTrue(sideBend.getValue("quadratus-lumborum") > extension.getValue("quadratus-lumborum"))
        assertTrue(extension.getValue("erector-spinae") > sideBend.getValue("erector-spinae"))
        assertTrue(legRaise.getValue("psoas-major") > legRaise.getValue("erector-spinae"))
        assertEquals(extension.values.sum(), sideBend.values.sum(), 0.0001)
    }
}
