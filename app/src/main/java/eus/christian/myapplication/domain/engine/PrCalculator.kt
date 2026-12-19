package eus.christian.myapplication.domain.engine

enum class E1RmFormula { EPLEY, BRZYCKI }

object PrCalculator {
    fun estimatedOneRepMax(
        weightKg: Double?,
        reps: Int?,
        rir: Int? = null,
        formula: E1RmFormula = E1RmFormula.EPLEY,
    ): Double? {
        if (weightKg == null || weightKg <= 0.0 || reps == null || reps !in 1..12) return null
        if (reps == 1) return weightKg
        val effectiveRir = (rir ?: 0).coerceIn(0, 10)
        return when (formula) {
            E1RmFormula.EPLEY -> {
                val effectiveReps = reps + effectiveRir
                weightKg * (1.0 + effectiveReps / 30.0)
            }
            E1RmFormula.BRZYCKI -> {
                if (reps >= 37) return null
                weightKg * 36.0 / (37.0 - reps)
            }
        }
    }
}
