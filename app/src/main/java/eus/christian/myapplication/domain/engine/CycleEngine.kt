package eus.christian.myapplication.domain.engine

import eus.christian.myapplication.domain.model.CycleImpact
import eus.christian.myapplication.domain.model.CyclePhase
import eus.christian.myapplication.domain.model.CycleSettings
import eus.christian.myapplication.domain.model.CycleState
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Estimación orientativa del estado del ciclo menstrual o embarazo para adaptar
 * recuperación, descanso y predicciones. No es consejo médico.
 */
object CycleEngine {
    fun evaluate(settings: CycleSettings, today: LocalDate): CycleState {
        if (settings.pregnancy) {
            val start = settings.pregnancyStart ?: settings.lastPeriodStart ?: return CycleState()
            val days = ChronoUnit.DAYS.between(start, today).toInt().coerceAtLeast(0)
            val week = days / 7
            val phase = when {
                days <= 13 * 7 -> CyclePhase.PREGNANCY_FIRST
                days <= 27 * 7 -> CyclePhase.PREGNANCY_SECOND
                else -> CyclePhase.PREGNANCY_THIRD
            }
            val impact = when (phase) {
                CyclePhase.PREGNANCY_FIRST -> CycleImpact(1.05, 0.96, 1.05)
                CyclePhase.PREGNANCY_SECOND -> CycleImpact(1.0, 0.98, 1.0)
                else -> CycleImpact(1.15, 0.92, 1.15)
            }
            return CycleState(
                active = true,
                phase = phase,
                pregnancyWeek = week,
                impact = impact,
            )
        }
        if (!settings.enabled) return CycleState()
        val start = settings.lastPeriodStart ?: return CycleState()
        val cycleLength = settings.cycleLengthDays.coerceIn(18, 60)
        val periodLength = settings.periodLengthDays.coerceIn(1, 15)
        val daysSinceStart = ChronoUnit.DAYS.between(start, today).toInt()
        if (daysSinceStart < 0) return CycleState()
        val cycleDay = (daysSinceStart % cycleLength) + 1
        val ovulationCenter = cycleLength / 2
        val phase = when {
            cycleDay <= periodLength -> CyclePhase.MENSTRUAL
            cycleDay in (ovulationCenter - 1)..(ovulationCenter + 1) -> CyclePhase.OVULATION
            cycleDay < ovulationCenter -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }
        val impact = when (phase) {
            CyclePhase.MENSTRUAL -> CycleImpact(1.10, 0.95, 1.10)
            CyclePhase.FOLLICULAR -> CycleImpact(0.95, 1.03, 1.0)
            CyclePhase.OVULATION -> CycleImpact(1.0, 1.05, 1.0)
            else -> CycleImpact(1.08, 0.97, 1.08)
        }
        return CycleState(
            active = true,
            phase = phase,
            cycleDay = cycleDay,
            daysUntilPeriod = (cycleLength - cycleDay + 1).coerceAtLeast(1),
            impact = impact,
        )
    }
}
