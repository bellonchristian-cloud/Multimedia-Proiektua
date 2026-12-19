package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.StepType
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

data class OccurrenceInput(
    val date: LocalDate,
    val status: OccurrenceStatus,
    val stepType: StepType,
)

data class PeriodConsistency(
    val adherencePercent: Double?,
    val completed: Int,
    val plannedElapsed: Int,
    val justified: Int,
    val unjustified: Int,
)

enum class CalendarDayMark { NONE, REST, COMPLETED, JUSTIFIED, UNJUSTIFIED, PLANNED }

object ConsistencyEngine {
    private fun isWorkout(occurrence: OccurrenceInput): Boolean =
        occurrence.stepType != StepType.REST && occurrence.date <= LocalDate.MAX

    private fun PeriodConsistency.compute(occurrences: List<OccurrenceInput>, from: LocalDate, to: LocalDate, today: LocalDate): PeriodConsistency {
        val relevant = occurrences.filter {
            isWorkout(it) && !it.date.isBefore(from) && !it.date.isAfter(to) &&
                !it.date.isAfter(today) && it.status != OccurrenceStatus.RESCHEDULED
        }
        val completed = relevant.count { it.status == OccurrenceStatus.COMPLETED }
        val justified = relevant.count { it.status == OccurrenceStatus.SKIPPED_JUSTIFIED }
        val unjustified = relevant.count { it.status == OccurrenceStatus.SKIPPED_UNJUSTIFIED }
        val plannedElapsed = relevant.size
        val denominator = plannedElapsed - justified
        val adherence = if (denominator <= 0) null else completed.toDouble() / denominator * 100.0
        return PeriodConsistency(adherence, completed, plannedElapsed, justified, unjustified)
    }

    fun weekly(occurrences: List<OccurrenceInput>, today: LocalDate): PeriodConsistency {
        val monday = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return PeriodConsistency(null, 0, 0, 0, 0).compute(occurrences, monday, sunday, today)
    }

    fun monthly(
        occurrences: List<OccurrenceInput>,
        today: LocalDate,
        month: YearMonth = YearMonth.from(today),
    ): PeriodConsistency {
        return PeriodConsistency(null, 0, 0, 0, 0).compute(
            occurrences,
            month.atDay(1),
            month.atEndOfMonth(),
            today,
        )
    }

    fun streak(occurrences: List<OccurrenceInput>, today: LocalDate): Int {
        val elapsed = occurrences
            .filter {
                isWorkout(it) &&
                    !it.date.isAfter(today) &&
                    it.status != OccurrenceStatus.RESCHEDULED &&
                    !(it.date == today && it.status == OccurrenceStatus.PLANNED)
            }
            .sortedBy { it.date }
        var streak = 0
        for (item in elapsed.asReversed()) {
            when (item.status) {
                OccurrenceStatus.COMPLETED, OccurrenceStatus.SKIPPED_JUSTIFIED -> streak++
                else -> break
            }
        }
        return streak
    }

    fun dayMark(occurrences: List<OccurrenceInput>, date: LocalDate): CalendarDayMark {
        val items = occurrences.filter { it.date == date }
        return when {
            items.isEmpty() -> CalendarDayMark.NONE
            items.any { it.status == OccurrenceStatus.COMPLETED } -> CalendarDayMark.COMPLETED
            items.any { it.status == OccurrenceStatus.SKIPPED_JUSTIFIED } -> CalendarDayMark.JUSTIFIED
            items.any { it.status == OccurrenceStatus.SKIPPED_UNJUSTIFIED } -> CalendarDayMark.UNJUSTIFIED
            items.any { it.stepType == StepType.REST || it.status == OccurrenceStatus.REST } -> CalendarDayMark.REST
            items.any { it.status == OccurrenceStatus.PLANNED || it.status == OccurrenceStatus.IN_PROGRESS } -> CalendarDayMark.PLANNED
            else -> CalendarDayMark.NONE
        }
    }

    fun calendarMarks(
        occurrences: List<OccurrenceInput>,
        yearMonth: YearMonth,
        today: LocalDate,
    ): Map<LocalDate, CalendarDayMark> {
        val byDate = occurrences
            .filter { YearMonth.from(it.date) == yearMonth }
            .groupBy { it.date }
        return (1..yearMonth.lengthOfMonth()).associate { day ->
            val date = yearMonth.atDay(day)
            date to dayMark(byDate[date].orEmpty(), date)
        }
    }
}
