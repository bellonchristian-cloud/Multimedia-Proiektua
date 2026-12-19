package eus.christian.myapplication.domain.repository

import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.CheckinSubmission
import eus.christian.myapplication.domain.model.RecoveryOverview
import java.time.Instant
import java.time.LocalDate

interface RecoveryRepository {
    suspend fun getOverview(now: Instant, today: LocalDate): RecoveryOverview

    suspend fun submitCheckin(
        muscleId: String,
        predictedRecovery: Double,
        perceivedRecovery: Double?,
        isAccurate: Boolean,
        reason: CheckinReason?,
        note: String?,
        today: LocalDate,
        now: Instant,
    )

    suspend fun submitCheckins(entries: List<CheckinSubmission>, today: LocalDate, now: Instant)
}
