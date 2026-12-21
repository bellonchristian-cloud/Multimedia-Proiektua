package eus.christian.myapplication

import eus.christian.myapplication.feature.exercises.LibraryMuscleArea
import eus.christian.myapplication.feature.exercises.libraryMuscleAreaByGroup
import eus.christian.myapplication.feature.exercises.libraryMuscleAreaFor
import eus.christian.myapplication.feature.exercises.libraryMuscleAreaGroups
import eus.christian.myapplication.feature.recovery.muscleListSections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMuscleAreasTest {
    @Test
    fun everyRecoveryMuscleGroupBelongsToExactlyOneGeneralArea() {
        val recoveryGroups = muscleListSections.map { it.id }
        val areaGroups = libraryMuscleAreaGroups.flatMap { it.groupIds }
        assertEquals("Grupo repetido entre áreas", areaGroups.size, areaGroups.toSet().size)
        assertEquals("Falta algún grupo de Recuperación en las áreas", recoveryGroups.toSet(), areaGroups.toSet())
        assertEquals(areaGroups.size, libraryMuscleAreaByGroup.size)
        libraryMuscleAreaGroups.forEach { group ->
            group.groupIds.forEach { groupId ->
                assertEquals(group.area, libraryMuscleAreaFor(groupId))
            }
        }
        assertEquals(LibraryMuscleArea.CORE, libraryMuscleAreaFor("serratus"))
        assertEquals(LibraryMuscleArea.CHEST, libraryMuscleAreaFor("chest"))
        assertTrue(libraryMuscleAreaGroups.all { it.groupIds.isNotEmpty() })
    }
}
