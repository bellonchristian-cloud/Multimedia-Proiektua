package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.domain.model.ExerciseRole

data class MuscleSetShare(
    val share: Double,
    val role: ExerciseRole,
)

data class EffectiveSetTotals(
    val directSets: Double,
    val indirectSets: Double,
) {
    val totalSets: Double get() = directSets + indirectSets
}

/**
 * Cuenta series efectivas semanales por parte muscular.
 *
 * Cada serie de trabajo completada se reparte con las mismas participaciones
 * (`MuscleActivationEngine.parts`) usadas para el volumen: las partes primarias
 * suman serie directa y las secundarias/estabilizadoras suman serie indirecta
 * ponderada. Las series unilaterales ("por lado") cuentan como dos.
 */
object MuscleEffectiveSetEngine {
    data class CompletedSet(
        val exerciseId: String,
        val isPerSide: Boolean,
    )

    fun aggregate(
        sets: List<CompletedSet>,
        sharesByExercise: Map<String, Map<String, MuscleSetShare>>,
    ): Map<String, EffectiveSetTotals> {
        val direct = mutableMapOf<String, Double>()
        val indirect = mutableMapOf<String, Double>()
        sets.forEach { set ->
            val sideMultiplier = if (set.isPerSide) 2.0 else 1.0
            sharesByExercise[set.exerciseId].orEmpty().forEach { (muscleId, share) ->
                if (share.share <= 0.0) return@forEach
                if (share.role == ExerciseRole.PRIMARY) {
                    direct[muscleId] = (direct[muscleId] ?: 0.0) + share.share * sideMultiplier
                } else {
                    indirect[muscleId] = (indirect[muscleId] ?: 0.0) + share.share * sideMultiplier
                }
            }
        }
        return (direct.keys + indirect.keys).associateWith { muscleId ->
            EffectiveSetTotals(
                directSets = direct[muscleId] ?: 0.0,
                indirectSets = indirect[muscleId] ?: 0.0,
            )
        }
    }
}
