package eus.christian.myapplication

import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.service.pendingSessionOccurrences
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionReminderTest {
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 19)

    private fun occurrence(
        id: String,
        status: OccurrenceStatus,
        stepType: StepType = StepType.WORKOUT,
    ) = ScheduledOccurrenceEntity(
        id = id,
        planId = "plan1",
        planSessionId = if (stepType == StepType.REST) null else "session1",
        stepType = stepType,
        plannedDate = today,
        status = status,
        createdAt = now,
        updatedAt = now,
    )

    private val activeSession = WorkoutSessionEntity(
        id = "ws1",
        sessionName = "Push",
        localDate = today,
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun onlyNotifiesPlannedWorkoutOrCardioWithoutActiveSession() {
        val occurrences = listOf(
            occurrence("workout", OccurrenceStatus.PLANNED, StepType.WORKOUT),
            occurrence("cardio", OccurrenceStatus.PLANNED, StepType.CARDIO),
            occurrence("rest", OccurrenceStatus.REST, StepType.REST),
            occurrence("skipped", OccurrenceStatus.SKIPPED_JUSTIFIED, StepType.WORKOUT),
            occurrence("completed", OccurrenceStatus.COMPLETED, StepType.WORKOUT),
            occurrence("inProgress", OccurrenceStatus.IN_PROGRESS, StepType.WORKOUT),
        )

        val pending = pendingSessionOccurrences(occurrences, activeSession = null)
        assertEquals(listOf("workout", "cardio"), pending.map { it.id })
        assertTrue(pendingSessionOccurrences(occurrences, activeSession).isEmpty())
    }
}
