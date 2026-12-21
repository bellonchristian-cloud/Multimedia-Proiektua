package eus.christian.myapplication

import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.domain.engine.MuscleStimulusEngine
import eus.christian.myapplication.domain.model.ExerciseRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleStimulusEngineTest {
    private val bench = ExerciseEntity(
        id = "0025",
        nameOriginal = "barbell bench press",
        category = "chest",
        bodyPart = "chest",
        equipment = "barbell",
        target = "pectorals",
    )
    private val muscles = listOf(
        ExerciseMuscleEntity("0025", "chest", ExerciseRole.PRIMARY, 1.0),
        ExerciseMuscleEntity("0025", "triceps-long-head", ExerciseRole.SECONDARY, 0.6),
        ExerciseMuscleEntity("0025", "teres-minor", ExerciseRole.STABILIZER, 0.2),
    )

    @Test
    fun accumulatesStimulusPerWorkingSetAndIgnoresStretches() {
        val target = mutableMapOf<String, Double>()
        MuscleStimulusEngine.addExercise(target, bench, muscles, workingSets = 2)
        assertEquals(2.0, target.getValue("upper-chest") + target.getValue("lower-chest"), 0.0001)
        assertTrue(target.getValue("triceps-long-head") > 0.0)
        assertTrue(target.getValue("teres-minor") > 0.0)
        assertTrue(target.getValue("lower-chest") > target.getValue("upper-chest"))
        val snapshot = target.toMap()

        MuscleStimulusEngine.addExercise(target, bench.copy(isStretch = true), muscles, workingSets = 3)
        MuscleStimulusEngine.addExercise(target, bench, muscles, workingSets = 0)
        assertEquals(snapshot, target)
        assertFalse(target.containsKey("biceps"))
    }
}
