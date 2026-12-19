package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.core.database.entity.ContextLogEntity
import eus.christian.myapplication.domain.model.CalibrationUpdate
import eus.christian.myapplication.domain.model.ContextUpdateResult
import eus.christian.myapplication.domain.model.CheckinReason
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

object CheckinEngine {
    private const val MIN_ADJUST_DIFF = 10.0

    fun directCalibration(
        currentHalfLife: Double,
        currentStimulusScale: Double,
        predictedRecovery: Double,
        perceivedRecovery: Double,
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
        val error = ((predictedRecovery - perceivedRecovery) / 100.0).coerceIn(-0.5, 0.5)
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
