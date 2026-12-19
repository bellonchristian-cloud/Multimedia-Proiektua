package eus.christian.myapplication.domain.engine

import java.time.Instant
import java.time.LocalDate

data class StepTrackerState(
    val day: LocalDate,
    val lastRaw: Long,
    val stepsToday: Int,
)

data class StepTrackerUpdate(
    val state: StepTrackerState,
    val previousDay: LocalDate? = null,
    val previousSteps: Int? = null,
    val stepsChanged: Boolean = false,
)

object StepBucketTracker {
    fun update(
        previous: StepTrackerState?,
        raw: Long,
        today: LocalDate,
    ): StepTrackerUpdate {
        if (previous == null) {
            return StepTrackerUpdate(StepTrackerState(today, raw, 0), stepsChanged = false)
        }
        if (previous.day != today) {
            return StepTrackerUpdate(
                state = StepTrackerState(today, raw, 0),
                previousDay = previous.day,
                previousSteps = previous.stepsToday,
                stepsChanged = true,
            )
        }
        if (raw < previous.lastRaw) {
            // Reinicio del sensor/dispositivo: conserva los pasos ya acumulados hoy.
            return StepTrackerUpdate(
                state = previous.copy(lastRaw = raw),
                stepsChanged = false,
            )
        }
        val delta = (raw - previous.lastRaw).coerceAtLeast(0)
        if (delta <= 0) {
            return StepTrackerUpdate(previous, stepsChanged = false)
        }
        return StepTrackerUpdate(
            state = previous.copy(
                lastRaw = raw,
                stepsToday = previous.stepsToday + delta.toInt(),
            ),
            stepsChanged = true,
        )
    }
}
