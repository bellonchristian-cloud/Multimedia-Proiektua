package eus.christian.myapplication.domain.engine

import java.time.LocalDate

data class StrengthEvolutionInput(
    val sessionId: String,
    val localDate: LocalDate,
    val weightKg: Double?,
    val reps: Int?,
    val repsRight: Int? = null,
    val rir: Int? = null,
    val isPerSide: Boolean = false,
    val equipment: String? = null,
)

data class StrengthEvolutionPoint(
    val localDate: LocalDate,
    val weightKg: Double,
    val reps: Int,
    val e1rmKg: Double,
    val deltaKg: Double?,
    val bestWeightKg: Double = weightKg,
    val bestWeightReps: Int = reps,
    val bestReps: Int = reps,
    val bestRepsWeightKg: Double = weightKg,
    val volumeKg: Double = 0.0,
    val setCount: Int = 0,
)

/**
 * Calcula la evolución de fuerza de un ejercicio a partir de sus series efectivas:
 * agrupa por sesión, obtiene la mejor serie, el 1RM estimado y el volumen, y muestra
 * hasta las últimas [maxSessions] sesiones con el delta de e1RM frente a la mejor marca anterior.
 */
object StrengthEvolutionEngine {
    private data class SessionAccumulator(
        val localDate: LocalDate,
        var bestE1rmKg: Double = 0.0,
        var bestE1rmWeightKg: Double = 0.0,
        var bestE1rmReps: Int = 0,
        var bestWeightKg: Double = 0.0,
        var bestWeightReps: Int = 0,
        var bestReps: Int = 0,
        var bestRepsWeightKg: Double = 0.0,
        var volumeKg: Double = 0.0,
        var setCount: Int = 0,
    )

    fun points(
        rows: List<StrengthEvolutionInput>,
        bodyWeightKg: Double?,
        maxSessions: Int = 12,
    ): List<StrengthEvolutionPoint> {
        if (rows.isEmpty() || maxSessions <= 0) return emptyList()
        val sessions = rows.groupBy { it.sessionId }.mapNotNull { (_, sessionRows) ->
            val accumulator = SessionAccumulator(sessionRows.first().localDate)
            sessionRows.forEach { row ->
                val reps = row.reps ?: return@forEach
                if (reps <= 0) return@forEach
                val weight = BodyWeightLoad.effectiveWeightKg(
                    enteredWeightKg = row.weightKg,
                    bodyWeightKg = bodyWeightKg,
                    isBodyWeight = BodyWeightLoad.isBodyWeightExercise(row.equipment),
                )
                if (weight <= 0.0) return@forEach
                val repsRight = row.repsRight ?: reps
                val strengthReps = if (row.isPerSide) maxOf(reps, repsRight) else reps
                val totalReps = if (row.isPerSide) reps + repsRight else reps
                val e1rm = PrCalculator.estimatedOneRepMax(weight, strengthReps, row.rir) ?: weight
                accumulator.setCount += 1
                accumulator.volumeKg += weight * totalReps
                if (e1rm > accumulator.bestE1rmKg ||
                    (e1rm == accumulator.bestE1rmKg && weight > accumulator.bestE1rmWeightKg)
                ) {
                    accumulator.bestE1rmKg = e1rm
                    accumulator.bestE1rmWeightKg = weight
                    accumulator.bestE1rmReps = strengthReps
                }
                if (weight > accumulator.bestWeightKg ||
                    (weight == accumulator.bestWeightKg && strengthReps > accumulator.bestWeightReps)
                ) {
                    accumulator.bestWeightKg = weight
                    accumulator.bestWeightReps = strengthReps
                }
                if (strengthReps > accumulator.bestReps ||
                    (strengthReps == accumulator.bestReps && weight > accumulator.bestRepsWeightKg)
                ) {
                    accumulator.bestReps = strengthReps
                    accumulator.bestRepsWeightKg = weight
                }
            }
            if (accumulator.bestE1rmKg <= 0.0) null else accumulator
        }.sortedBy { it.localDate }
        if (sessions.isEmpty()) return emptyList()
        var previousBest: Double? = null
        return sessions.takeLast(maxSessions).map { session ->
            val previous = previousBest
            val delta = previous?.let { session.bestE1rmKg - it }
            if (previous == null || session.bestE1rmKg > previous) {
                previousBest = session.bestE1rmKg
            }
            StrengthEvolutionPoint(
                localDate = session.localDate,
                weightKg = session.bestE1rmWeightKg,
                reps = session.bestE1rmReps,
                e1rmKg = session.bestE1rmKg,
                deltaKg = delta,
                bestWeightKg = session.bestWeightKg,
                bestWeightReps = session.bestWeightReps,
                bestReps = session.bestReps,
                bestRepsWeightKg = session.bestRepsWeightKg,
                volumeKg = session.volumeKg,
                setCount = session.setCount,
            )
        }
    }
}
