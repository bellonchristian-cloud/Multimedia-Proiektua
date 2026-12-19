package eus.christian.myapplication

import eus.christian.myapplication.domain.engine.MuscleEffectiveSetEngine
import eus.christian.myapplication.domain.engine.MuscleSetShare
import eus.christian.myapplication.domain.model.ExerciseRole
import org.junit.Assert.assertEquals
import org.junit.Test

class MuscleEffectiveSetEngineTest {
    private val shares = mapOf(
        "bench" to mapOf(
            "upper-chest" to MuscleSetShare(0.32, ExerciseRole.PRIMARY),
            "lower-chest" to MuscleSetShare(0.68, ExerciseRole.PRIMARY),
            "triceps" to MuscleSetShare(0.315, ExerciseRole.SECONDARY),
            "front-deltoid" to MuscleSetShare(0.208, ExerciseRole.SECONDARY),
            "lateral-deltoid" to MuscleSetShare(0.065, ExerciseRole.SECONDARY),
            "rear-deltoid" to MuscleSetShare(0.025, ExerciseRole.SECONDARY),
            "abs" to MuscleSetShare(0.125, ExerciseRole.STABILIZER),
        ),
    )

    @Test
    fun splitsDirectAndIndirectSetsUsingExerciseShares() {
        val result = MuscleEffectiveSetEngine.aggregate(
            sets = listOf(
                MuscleEffectiveSetEngine.CompletedSet("bench", isPerSide = false),
                MuscleEffectiveSetEngine.CompletedSet("bench", isPerSide = true),
                MuscleEffectiveSetEngine.CompletedSet("missing", isPerSide = false),
            ),
            sharesByExercise = shares,
        )

        val upper = result.getValue("upper-chest")
        val lower = result.getValue("lower-chest")
        assertEquals(0.96, upper.directSets, 0.0001)
        assertEquals(2.04, lower.directSets, 0.0001)
        assertEquals(0.0, upper.indirectSets, 0.0001)
        assertEquals(3.0, upper.directSets + lower.directSets, 0.0001)

        val triceps = result.getValue("triceps")
        assertEquals(0.0, triceps.directSets, 0.0001)
        assertEquals(0.945, triceps.indirectSets, 0.0001)
        assertEquals(0.945, triceps.totalSets, 0.0001)

        val frontDelt = result.getValue("front-deltoid")
        assertEquals(0.624, frontDelt.indirectSets, 0.0001)
        assertEquals(0.375, result.getValue("abs").indirectSets, 0.0001)
    }
}
