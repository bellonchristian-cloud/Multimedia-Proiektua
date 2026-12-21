package eus.christian.myapplication

import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.feature.exercises.ExerciseMuscleGroupUi
import eus.christian.myapplication.feature.exercises.ExerciseMusclePartUi
import eus.christian.myapplication.feature.exercises.MuscleBodyArea
import eus.christian.myapplication.feature.exercises.bodyAreaFor
import eus.christian.myapplication.feature.exercises.groupMuscleAreas
import eus.christian.myapplication.feature.recovery.muscleListSections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleBodyAreasTest {
    @Test
    fun everyVisibleMuscleAndGroupHasABodyArea() {
        val allIds = muscleListSections.flatMap { it.allMuscleIds } +
            listOf("pectoralis-minor", "transverse-abdominis")
        allIds.forEach { id ->
            assertNotEquals("Sin área corporal: $id", MuscleBodyArea.OTHER, bodyAreaFor(id))
        }
        assertEquals(MuscleBodyArea.CHEST, bodyAreaFor("chest"))
        assertEquals(MuscleBodyArea.CHEST, bodyAreaFor("pectoralis-minor"))
        assertEquals(MuscleBodyArea.BACK, bodyAreaFor("upper-back"))
        assertEquals(MuscleBodyArea.BACK, bodyAreaFor("middle-trapezius"))
        assertEquals(MuscleBodyArea.SHOULDERS, bodyAreaFor("rotator-cuff"))
        assertEquals(MuscleBodyArea.ARMS, bodyAreaFor("brachialis"))
        assertEquals(MuscleBodyArea.CORE, bodyAreaFor("transverse-abdominis"))
        assertEquals(MuscleBodyArea.LEGS, bodyAreaFor("quadriceps"))
        assertEquals(MuscleBodyArea.LEGS, bodyAreaFor("gastrocnemius"))
        assertEquals(MuscleBodyArea.NECK, bodyAreaFor("levator-scapulae"))
    }

    @Test
    fun groupsAreGroupedByAreaPreservingDominanceOrder() {
        val part = ExerciseMusclePartUi(
            muscleId = "central-quad",
            role = ExerciseRole.PRIMARY,
            stimulus = 1.0,
            relativePercent = 100,
        )
        val groups = listOf(
            ExerciseMuscleGroupUi("quadriceps", ExerciseRole.PRIMARY, listOf(part)),
            ExerciseMuscleGroupUi("abs", ExerciseRole.SECONDARY, emptyList()),
            ExerciseMuscleGroupUi("chest", ExerciseRole.SECONDARY, emptyList()),
            ExerciseMuscleGroupUi("hamstring", ExerciseRole.SECONDARY, emptyList()),
            ExerciseMuscleGroupUi("gluteal", ExerciseRole.STABILIZER, emptyList()),
        )
        val areas = groupMuscleAreas(groups)
        assertEquals(
            listOf(MuscleBodyArea.LEGS, MuscleBodyArea.CORE, MuscleBodyArea.CHEST),
            areas.map { it.area },
        )
        assertEquals(
            listOf("quadriceps", "hamstring", "gluteal"),
            areas.first().groups.map { it.groupId },
        )
        assertTrue(groupMuscleAreas(emptyList()).isEmpty())
    }
}
