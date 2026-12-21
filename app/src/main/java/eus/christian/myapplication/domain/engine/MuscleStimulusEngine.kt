package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity

/**
 * Acumula el estímulo muscular total de una sesión o plan:
 * cada serie de trabajo aporta la participación de cada parte según el ejercicio.
 * Los estiramientos no generan estímulo.
 */
object MuscleStimulusEngine {
    fun addExercise(
        target: MutableMap<String, Double>,
        exercise: ExerciseEntity,
        muscles: List<ExerciseMuscleEntity>,
        workingSets: Int,
    ) {
        if (workingSets <= 0 || exercise.isStretch || muscles.isEmpty()) return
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
        parts.forEach { part ->
            target[part.muscleId] = (target[part.muscleId] ?: 0.0) + part.stimulus * workingSets
        }
    }
}
