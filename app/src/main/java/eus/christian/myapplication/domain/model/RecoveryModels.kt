package eus.christian.myapplication.domain.model

import eus.christian.myapplication.core.database.entity.ContextLogEntity
import java.time.Instant

enum class RecoveryStatus { RECOVERED, PARTIAL, FATIGUED }

enum class CheckinDirection { LESS_RECOVERED, MORE_RECOVERED }

data class MuscleRecovery(
    val muscleId: String,
    val recoveryPercent: Double,
    val fatigue: Double,
    val status: RecoveryStatus,
    val lastTrainedAt: Instant?,
)

data class RecoveryOverview(
    val muscles: Map<String, MuscleRecovery>,
    val eligibleForCheckin: List<MuscleRecovery>,
    val checkedToday: Set<String>,
    val recentCheckins: List<eus.christian.myapplication.core.database.entity.DailyCheckinEntity>,
    val recentFailureSets: Int = 0,
)

data class CheckinSubmission(
    val muscleId: String,
    val predictedRecovery: Double,
    val perceivedRecovery: Double?,
    val isAccurate: Boolean,
    val reason: CheckinReason?,
    val note: String?,
)

data class RecoverySetInput(
    val completedAt: Instant,
    val reps: Int?,
    val rir: Int?,
    val targetRir: Int?,
    val isWarmup: Boolean,
    val isPerSide: Boolean,
    val muscleId: String,
    val implication: Double,
)

data class CardioRecoveryInput(
    val performedAt: Instant,
    val type: CardioType,
    val intensity: Intensity,
)

data class CalibrationUpdate(
    val halfLifeBefore: Double,
    val halfLifeAfter: Double,
    val stimulusScaleBefore: Double,
    val stimulusScaleAfter: Double,
    val changed: Boolean,
)

data class ContextUpdateResult(
    val context: ContextLogEntity?,
    val updated: Boolean,
)
