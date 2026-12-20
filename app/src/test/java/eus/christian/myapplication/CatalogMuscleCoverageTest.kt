package eus.christian.myapplication

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.CatalogFile
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.domain.engine.ExerciseActivationContext
import eus.christian.myapplication.domain.engine.MuscleActivationEngine
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.feature.recovery.muscleListSections
import eus.christian.myapplication.feature.recovery.muscleSectionByMuscle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogMuscleCoverageTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun everyRecoveryGroupAndPartHasAtLeastOneExercise() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val payload = context.assets.open("catalog/catalog.json").bufferedReader().use { it.readText() }
        val catalog = json.decodeFromString(CatalogFile.serializer(), payload)
        val involvedGroups = mutableSetOf<String>()
        val emphasizedIds = mutableSetOf<String>()
        catalog.exercises.filterNot { it.isCardio }.forEach { exercise ->
            val muscles = exercise.muscles.map {
                ExerciseMuscleEntity(
                    exerciseId = exercise.id,
                    muscleId = it.muscleId,
                    role = ExerciseRole.valueOf(it.role),
                    coefficient = it.coefficient,
                )
            }
            exercise.muscles.mapNotNull { muscleSectionByMuscle[it.muscleId] }.forEach { involvedGroups += it }
            val parts = MuscleActivationEngine.parts(
                ExerciseActivationContext(
                    nameOriginal = exercise.nameOriginal,
                    target = exercise.target,
                    muscleGroup = exercise.muscleGroup,
                    equipment = exercise.equipment,
                    category = exercise.category,
                    bodyPart = exercise.bodyPart,
                ),
                muscles,
            )
            parts.filter { it.role == ExerciseRole.PRIMARY }
                .groupBy { it.coarseMuscleId }
                .forEach { (_, group) ->
                    val maxStimulus = group.maxOf { it.stimulus }
                    group.filter { it.stimulus >= maxStimulus - 1e-9 }
                        .forEach { emphasizedIds += it.muscleId }
                }
        }
        muscleListSections.forEach { section ->
            assertTrue(
                "Grupo muscular sin ejercicios: ${section.id}",
                section.id in involvedGroups,
            )
            val parts = if (section.partIds.isNotEmpty()) section.partIds else listOf(section.id)
            parts.forEach { part ->
                assertTrue(
                    "Parte muscular sin ejercicio con énfasis primario: $part (${section.id})",
                    part in emphasizedIds,
                )
            }
        }
    }
}
