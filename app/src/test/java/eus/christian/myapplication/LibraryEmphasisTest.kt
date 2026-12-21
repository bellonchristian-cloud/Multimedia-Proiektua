package eus.christian.myapplication

import eus.christian.myapplication.core.database.dao.ExerciseDisplayRow
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.ExerciseType
import eus.christian.myapplication.feature.exercises.ExerciseRowUi
import eus.christian.myapplication.feature.exercises.exerciseStimulusBreakdown
import eus.christian.myapplication.feature.exercises.filterLibraryRows
import eus.christian.myapplication.feature.exercises.primaryMuscleStimuli
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryEmphasisTest {
    private fun exercise(
        id: String,
        name: String = id,
        equipment: String = "dumbbell",
    ) = ExerciseEntity(
        id = id,
        nameOriginal = name,
        category = "chest",
        bodyPart = "chest",
        equipment = equipment,
        target = "pectorals",
    )

    private fun row(
        id: String,
        stimuli: Map<String, Double>,
        equipment: String = "dumbbell",
        groups: Set<String> = setOf("chest"),
        allStimuli: Map<String, Double> = stimuli,
        roles: Map<String, ExerciseRole> = stimuli.keys.associateWith { ExerciseRole.PRIMARY },
    ): ExerciseRowUi {
        val entity = exercise(id, id, equipment)
        return ExerciseRowUi(
            row = ExerciseDisplayRow(exercise = entity, displayName = id),
            categoryLabel = "Pecho",
            equipmentLabel = equipment,
            primaryMuscleStimuli = stimuli,
            allMuscleStimuli = allStimuli,
            muscleRoles = roles,
            muscleGroupIds = groups,
            normalizedSearchText = id,
        )
    }

    @Test
    fun primaryStimuliIncludeEveryPrimaryMuscleNotOnlyGroupMaximum() {
        val movement = exercise("incline", "dumbbell incline press")
        val muscles = listOf(
            ExerciseMuscleEntity("incline", "upper-chest", ExerciseRole.PRIMARY, 0.75),
            ExerciseMuscleEntity("incline", "lower-chest", ExerciseRole.PRIMARY, 1.0),
            ExerciseMuscleEntity("incline", "front-deltoid", ExerciseRole.SECONDARY, 0.60),
            ExerciseMuscleEntity("incline", "triceps-lateral-head", ExerciseRole.STABILIZER, 0.25),
        )
        val stimuli = primaryMuscleStimuli(movement, muscles)
        assertEquals(setOf("upper-chest", "lower-chest"), stimuli.keys)
        assertTrue(stimuli.getValue("upper-chest") > 0.0)
        assertFalse("front-deltoid" in stimuli)
        assertFalse("triceps-lateral-head" in stimuli)

        val coreExercise = exercise("rollout", "barbell rollerout")
        val coreMuscles = listOf(
            ExerciseMuscleEntity("rollout", "upper-abs", ExerciseRole.PRIMARY, 1.0),
            ExerciseMuscleEntity("rollout", "transverse-abdominis", ExerciseRole.PRIMARY, 0.80),
            ExerciseMuscleEntity("rollout", "obliques", ExerciseRole.SECONDARY, 0.50),
        )
        val coreStimuli = primaryMuscleStimuli(coreExercise, coreMuscles)
        assertTrue("transverse-abdominis" in coreStimuli)
        assertFalse("obliques" in coreStimuli)
    }

    @Test
    fun emphasisFilterShowsAllPrimaryExercisesAndSortsByStimulusDescending() {
        val rows = listOf(
            row("low", mapOf("upper-chest" to 0.75, "lower-chest" to 1.0)),
            row("high", mapOf("upper-chest" to 1.0)),
            row("other", mapOf("lower-chest" to 1.0)),
            row("mid", mapOf("upper-chest" to 0.90, "triceps-lateral-head" to 0.50)),
            row("cardio", mapOf("upper-chest" to 1.0), equipment = "dumbbell"),
        ).mapIndexed { index, item ->
            if (index == 4) {
                item.copy(
                    row = item.row.copy(exercise = item.row.exercise.copy(isCardio = true)),
                )
            } else {
                item
            }
        }

        val filtered = filterLibraryRows(
            rows = rows,
            type = ExerciseType.STRENGTH,
            groupFilter = null,
            equipmentFilter = null,
            emphasisFilter = "upper-chest",
            terms = emptyList(),
        )
        assertEquals(listOf("high", "mid", "low"), filtered.map { it.row.exercise.id })
        assertEquals(1.0, filtered[0].primaryMuscleStimuli.getValue("upper-chest"), 0.0001)
        assertEquals(0.75, filtered[2].primaryMuscleStimuli.getValue("upper-chest"), 0.0001)

        // El músculo debe ser PRIMARY; un ejercicio donde solo es secundario/estabilizador no aparece.
        val secondaryOnly = filterLibraryRows(
            rows = rows,
            type = ExerciseType.STRENGTH,
            groupFilter = null,
            equipmentFilter = null,
            emphasisFilter = "front-deltoid",
            terms = emptyList(),
        )
        assertTrue(secondaryOnly.isEmpty())

        // El filtro de énfasis no ordena ni se aplica fuera de Fuerza.
        val cardio = filterLibraryRows(
            rows = rows,
            type = ExerciseType.CARDIO,
            groupFilter = null,
            equipmentFilter = null,
            emphasisFilter = "upper-chest",
            terms = emptyList(),
        )
        assertEquals(listOf("cardio"), cardio.map { it.row.exercise.id })
    }

    @Test
    fun emphasisFallsBackToSecondaryAndStabilizerWhenNoPrimaryExists() {
        val rows = listOf(
            row(
                "secondaryLow",
                emptyMap(),
                allStimuli = mapOf("serratus" to 0.25, "upper-chest" to 1.0),
                roles = mapOf("serratus" to ExerciseRole.SECONDARY, "upper-chest" to ExerciseRole.PRIMARY),
            ),
            row(
                "stabilizer",
                emptyMap(),
                allStimuli = mapOf("serratus" to 0.10, "upper-chest" to 0.72),
                roles = mapOf("serratus" to ExerciseRole.STABILIZER, "upper-chest" to ExerciseRole.PRIMARY),
            ),
            row(
                "secondaryHigh",
                emptyMap(),
                allStimuli = mapOf("serratus" to 0.45, "upper-chest" to 0.9),
                roles = mapOf("serratus" to ExerciseRole.SECONDARY, "upper-chest" to ExerciseRole.PRIMARY),
            ),
            row(
                "unrelated",
                emptyMap(),
                allStimuli = mapOf("biceps" to 1.0),
                roles = mapOf("biceps" to ExerciseRole.PRIMARY),
            ),
        )
        val fallback = filterLibraryRows(
            rows = rows,
            type = ExerciseType.STRENGTH,
            groupFilter = null,
            equipmentFilter = null,
            emphasisFilter = "serratus",
            terms = emptyList(),
        )
        assertEquals(
            listOf("secondaryHigh", "secondaryLow", "stabilizer"),
            fallback.map { it.row.exercise.id },
        )
        assertEquals(ExerciseRole.SECONDARY, fallback[0].muscleRoles["serratus"])
        assertEquals(ExerciseRole.STABILIZER, fallback[2].muscleRoles["serratus"])

        val withPrimary = rows + row(
            "primary",
            mapOf("serratus" to 0.5),
            allStimuli = mapOf("serratus" to 0.5),
            roles = mapOf("serratus" to ExerciseRole.PRIMARY),
        )
        val primaryOnly = filterLibraryRows(
            rows = withPrimary,
            type = ExerciseType.STRENGTH,
            groupFilter = null,
            equipmentFilter = null,
            emphasisFilter = "serratus",
            terms = emptyList(),
        )
        assertEquals(listOf("primary"), primaryOnly.map { it.row.exercise.id })
    }

    @Test
    fun emphasisPercentageMatchesExerciseDetailRelativePercentage() {
        val reverseGripPress = exercise("0048", "barbell incline reverse-grip press", "barbell")
        val muscles = listOf(
            ExerciseMuscleEntity("0048", "upper-chest", ExerciseRole.PRIMARY, 1.0),
            ExerciseMuscleEntity("0048", "front-deltoid", ExerciseRole.SECONDARY, 0.5),
            ExerciseMuscleEntity("0048", "triceps-lateral-head", ExerciseRole.SECONDARY, 0.45),
            ExerciseMuscleEntity("0048", "triceps-long-head", ExerciseRole.SECONDARY, 0.55),
            ExerciseMuscleEntity("0048", "triceps-medial-head", ExerciseRole.STABILIZER, 0.2),
        )
        val (stimuli, maxStimulus) = exerciseStimulusBreakdown(reverseGripPress, muscles)
        val lowerChest = stimuli.getValue("lower-chest")
        val percent = ((lowerChest / maxStimulus) * 100.0).roundToInt()
        assertEquals(39, percent)
    }
}
