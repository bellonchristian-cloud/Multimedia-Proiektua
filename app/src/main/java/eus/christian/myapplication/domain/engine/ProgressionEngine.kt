package eus.christian.myapplication.domain.engine

import kotlin.math.max
import kotlin.math.min

enum class ProgressionAction {
    INCREASE_WEIGHT,
    KEEP_LOAD_INCREMENT_REPS,
    KEEP_LOAD_HOLD,
    MAINTAIN_AFTER_PAUSE,
}

data class ProgressionConfig(
    val repMin: Int,
    val repMax: Int,
    val targetRir: Int? = 2,
    val incrementKg: Double = 2.5,
    val enabled: Boolean = true,
)

data class WorkingSetInput(
    val reps: Int?,
    val rir: Int?,
    val weightKg: Double?,
    val completed: Boolean = true,
    val isWarmup: Boolean = false,
)

data class ProgressionSuggestion(
    val currentWeightKg: Double?,
    val suggestedWeightKg: Double?,
    val suggestedRepsMin: Int,
    val suggestedRepsMax: Int,
    val action: ProgressionAction,
)

object ProgressionEngine {
    fun suggest(
        config: ProgressionConfig,
        sets: List<WorkingSetInput>,
        plannedWorkingSets: Int? = null,
        daysSinceLastSession: Long? = null,
    ): ProgressionSuggestion {
        val working = sets.filter { it.completed && !it.isWarmup }
        val lastWeight = working.mapNotNull { it.weightKg }.lastOrNull()
            ?: sets.filter { !it.isWarmup }.mapNotNull { it.weightKg }.lastOrNull()
        val fallback = ProgressionSuggestion(
            currentWeightKg = lastWeight,
            suggestedWeightKg = lastWeight,
            suggestedRepsMin = config.repMin,
            suggestedRepsMax = config.repMax,
            action = ProgressionAction.KEEP_LOAD_HOLD,
        )
        if (!config.enabled || working.isEmpty()) return fallback
        if (plannedWorkingSets != null && working.size < plannedWorkingSets) return fallback
        if (daysSinceLastSession != null && daysSinceLastSession > 14) {
            return fallback.copy(action = ProgressionAction.MAINTAIN_AFTER_PAUSE)
        }
        val reps = working.mapNotNull { it.reps }
        if (reps.isEmpty()) return fallback

        val allHitMax = reps.all { it >= config.repMax }
        val avgRir = working.mapNotNull { it.rir }.takeIf { it.isNotEmpty() }?.average()
        val targetRir = config.targetRir

        if (allHitMax) {
            val tooHard = avgRir != null && targetRir != null && avgRir < targetRir - 1
            if (tooHard) return fallback
            if (config.incrementKg > 0 && lastWeight != null) {
                val newWeight = lastWeight + config.incrementKg
                return ProgressionSuggestion(
                    currentWeightKg = lastWeight,
                    suggestedWeightKg = newWeight,
                    suggestedRepsMin = config.repMin,
                    suggestedRepsMax = config.repMin + 1,
                    action = ProgressionAction.INCREASE_WEIGHT,
                )
            }
            return fallback.copy(
                suggestedRepsMin = config.repMax,
                suggestedRepsMax = config.repMax,
                action = ProgressionAction.KEEP_LOAD_HOLD,
            )
        }

        val nextMin = min(config.repMax, max(config.repMin, (reps.minOrNull() ?: config.repMin) + 1))
        val nextMax = min(config.repMax, (reps.maxOrNull() ?: config.repMin) + 1)
        return ProgressionSuggestion(
            currentWeightKg = lastWeight,
            suggestedWeightKg = lastWeight,
            suggestedRepsMin = nextMin,
            suggestedRepsMax = max(nextMin, nextMax),
            action = ProgressionAction.KEEP_LOAD_INCREMENT_REPS,
        )
    }
}
