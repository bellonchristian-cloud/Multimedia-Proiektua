package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.domain.model.CalibrationUpdate
import eus.christian.myapplication.domain.model.ContextUpdateResult
import eus.christian.myapplication.domain.model.CheckinReason
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

object CheckinEngine {
    const val MIN_ADJUST_DIFF = 1.0
    const val REVERSAL_DAMPING = 0.5
    private const val MAX_ERROR = 0.5

    /** Solo un desacuerdo sin motivo recalibra el modelo; un motivo explica la diferencia. */
    fun shouldCalibrate(isAccurate: Boolean, reason: CheckinReason?): Boolean =
        !isAccurate && (reason == null || reason == CheckinReason.NO_REASON)

    fun errorDirection(predictedRecovery: Double, perceivedRecovery: Double): Int {
        val diff = predictedRecovery - perceivedRecovery
        return when {
            abs(diff) < MIN_ADJUST_DIFF -> 0
            diff > 0.0 -> 1
            else -> -1
        }
    }

    /** Última dirección de ajuste con cambio efectivo (ignora aciertos y diferencias mínimas). */
    fun lastErrorDirection(checkins: List<DailyCheckinEntity>): Int =
        checkins.asReversed().asSequence()
            .filter { shouldCalibrate(it.isAccurate, it.reasonCode) }
            .mapNotNull { checkin ->
                val perceived = checkin.perceivedRecovery ?: return@mapNotNull null
                errorDirection(checkin.predictedRecovery, perceived).takeIf { it != 0 }
            }
            .firstOrNull() ?: 0

    fun directCalibration(
        currentHalfLife: Double,
        currentStimulusScale: Double,
        predictedRecovery: Double,
        perceivedRecovery: Double,
        previousErrorDirection: Int = 0,
    ): CalibrationUpdate {
        if (abs(predictedRecovery - perceivedRecovery) < MIN_ADJUST_DIFF) {
            return CalibrationUpdate(
                halfLifeBefore = currentHalfLife,
                halfLifeAfter = currentHalfLife,
                stimulusScaleBefore = currentStimulusScale,
                stimulusScaleAfter = currentStimulusScale,
                changed = false,
            )
        }
        val rawError = ((predictedRecovery - perceivedRecovery) / 100.0).coerceIn(-MAX_ERROR, MAX_ERROR)
        val currentDirection = when {
            rawError > 0.0 -> 1
            rawError < 0.0 -> -1
            else -> 0
        }
        val previousDirection = previousErrorDirection.coerceIn(-1, 1)
        val reversal = previousDirection != 0 &&
            currentDirection != 0 &&
            currentDirection != previousDirection
        val error = if (reversal) rawError * REVERSAL_DAMPING else rawError
        val factor = 1.0 + error * 0.25
        val newHalfLife = (currentHalfLife * factor).coerceIn(24.0, 120.0)
        val newStimulusScale = (currentStimulusScale * (1.0 + error * 0.10)).coerceIn(0.6, 1.5)
        return CalibrationUpdate(
            halfLifeBefore = currentHalfLife,
            halfLifeAfter = newHalfLife,
            stimulusScaleBefore = currentStimulusScale,
            stimulusScaleAfter = newStimulusScale,
            changed = abs(newHalfLife - currentHalfLife) > 1e-6 || abs(newStimulusScale - currentStimulusScale) > 1e-6,
        )
    }

    fun repeatedContextCalibration(
        currentHalfLife: Double,
        currentStimulusScale: Double,
        predictedRecovery: Double,
        perceivedRecovery: Double,
    ): CalibrationUpdate {
        val factor = when {
            predictedRecovery > perceivedRecovery + 1.0 -> 1.03
            predictedRecovery < perceivedRecovery - 1.0 -> 0.97
            else -> 1.0
        }
        val newHalfLife = (currentHalfLife * factor).coerceIn(24.0, 120.0)
        return CalibrationUpdate(
            halfLifeBefore = currentHalfLife,
            halfLifeAfter = newHalfLife,
            stimulusScaleBefore = currentStimulusScale,
            stimulusScaleAfter = currentStimulusScale,
            changed = abs(newHalfLife - currentHalfLife) > 1e-6,
        )
    }

    fun mergeContext(
        existing: ContextLogEntity?,
        reason: CheckinReason,
        today: LocalDate,
        now: Instant,
    ): ContextUpdateResult {
        if (reason == CheckinReason.NO_REASON) return ContextUpdateResult(existing, false)
        val base = existing ?: ContextLogEntity(
            localDate = today,
            createdAt = now,
            updatedAt = now,
        )
        val updated = when (reason) {
            CheckinReason.SLEEP -> base.copy(sleepAdequate = false)
            CheckinReason.CALORIES -> base.copy(caloriesAdequate = false)
            CheckinReason.OTHER_EFFORT -> base.copy(extraEffort = true)
            CheckinReason.STRESS -> base.copy(stress = true)
            CheckinReason.ILLNESS -> base.copy(illness = true)
            CheckinReason.NO_REASON -> base
        }.copy(updatedAt = now)
        return ContextUpdateResult(updated, updated != existing)
    }
}
