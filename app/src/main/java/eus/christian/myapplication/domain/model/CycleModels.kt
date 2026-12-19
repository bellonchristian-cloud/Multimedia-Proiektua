package eus.christian.myapplication.domain.model

import java.time.LocalDate

data class CycleSettings(
    val enabled: Boolean = false,
    val lastPeriodStart: LocalDate? = null,
    val cycleLengthDays: Int = 28,
    val periodLengthDays: Int = 5,
    val pregnancy: Boolean = false,
    val pregnancyStart: LocalDate? = null,
)

enum class CyclePhase {
    MENSTRUAL,
    FOLLICULAR,
    OVULATION,
    LUTEAL,
    PREGNANCY_FIRST,
    PREGNANCY_SECOND,
    PREGNANCY_THIRD,
}

data class CycleImpact(
    val fatigueMultiplier: Double = 1.0,
    val performanceFactor: Double = 1.0,
    val restMultiplier: Double = 1.0,
)

data class CycleState(
    val active: Boolean = false,
    val phase: CyclePhase? = null,
    val cycleDay: Int? = null,
    val daysUntilPeriod: Int? = null,
    val pregnancyWeek: Int? = null,
    val impact: CycleImpact = CycleImpact(),
)
