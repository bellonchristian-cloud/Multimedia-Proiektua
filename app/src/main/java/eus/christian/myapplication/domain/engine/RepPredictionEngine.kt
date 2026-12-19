package eus.christian.myapplication.domain.engine

enum class PredictionConfidence { HIGH, MEDIUM, LOW }

data class RepPrediction(
    val suggestedWeightKg: Double?,
    val repsMin: Int,
    val repsMax: Int,
    val confidence: PredictionConfidence,
    val usesRecoveryWarning: Boolean,
    val usesLightWarning: Boolean,
    val usesCycleWarning: Boolean = false,
)

object RepPredictionEngine {
    fun predict(
        config: ProgressionConfig,
        sets: List<WorkingSetInput>,
        plannedWorkingSets: Int? = null,
        daysSinceLastSession: Long? = null,
        recoveryPercent: Double? = null,
        recentSessionsWithData: Int = 0,
        hasRirData: Boolean = sets.any { !it.isWarmup && it.completed && it.rir != null },
        performanceFactor: Double = 1.0,
    ): RepPrediction {
        val suggestion = ProgressionEngine.suggest(config, sets, plannedWorkingSets, daysSinceLastSession)
        val working = sets.filter { it.completed && !it.isWarmup }
        var weight = suggestion.suggestedWeightKg
        var repsMin = suggestion.suggestedRepsMin
        var repsMax = suggestion.suggestedRepsMax
        var recoveryWarning = false
        var lightWarning = false
        var cycleWarning = false

        if (recoveryPercent != null && recoveryPercent < 60.0) {
            if (recoveryPercent < 40.0) {
                lightWarning = true
                weight = weight?.let { it * 0.9 }
                repsMin = (config.repMin - 1).coerceAtLeast(1)
                repsMax = config.repMin
            } else {
                recoveryWarning = true
                repsMin = working.mapNotNull { it.reps }.minOrNull() ?: config.repMin
                repsMax = minOf(config.repMax, (working.mapNotNull { it.reps }.maxOrNull() ?: config.repMin))
                if (repsMax < repsMin) repsMax = repsMin
            }
        }

        val cycleFactor = performanceFactor.coerceIn(0.85, 1.10)
        if (cycleFactor < 0.995 && weight != null) {
            cycleWarning = true
            val adjusted = weight * cycleFactor
            weight = kotlin.math.round(adjusted / 0.5) * 0.5
        }
        val confidence = when {
            recentSessionsWithData >= 2 && hasRirData -> PredictionConfidence.HIGH
            recentSessionsWithData >= 1 && working.isNotEmpty() -> PredictionConfidence.MEDIUM
            else -> PredictionConfidence.LOW
        }
        return RepPrediction(
            suggestedWeightKg = weight,
            repsMin = repsMin,
            repsMax = repsMax,
            confidence = confidence,
            usesRecoveryWarning = recoveryWarning,
            usesLightWarning = lightWarning,
            usesCycleWarning = cycleWarning,
        )
    }
}
