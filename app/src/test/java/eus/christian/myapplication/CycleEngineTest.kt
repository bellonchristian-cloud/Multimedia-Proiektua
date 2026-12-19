package eus.christian.myapplication

import eus.christian.myapplication.domain.engine.CycleEngine
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.domain.model.CyclePhase
import eus.christian.myapplication.domain.model.CycleSettings
import eus.christian.myapplication.domain.model.RecoverySetInput
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleEngineTest {
    private val lastPeriod = LocalDate.of(2026, 12, 1)
    private val settings = CycleSettings(
        enabled = true,
        lastPeriodStart = lastPeriod,
        cycleLengthDays = 28,
        periodLengthDays = 5,
    )

    @Test
    fun computesCyclePhasesFromLastPeriod() {
        assertEquals(CyclePhase.MENSTRUAL, CycleEngine.evaluate(settings, LocalDate.of(2026, 12, 2)).phase)
        assertEquals(CyclePhase.FOLLICULAR, CycleEngine.evaluate(settings, LocalDate.of(2026, 12, 10)).phase)
        assertEquals(CyclePhase.OVULATION, CycleEngine.evaluate(settings, LocalDate.of(2026, 12, 14)).phase)
        assertEquals(CyclePhase.LUTEAL, CycleEngine.evaluate(settings, LocalDate.of(2026, 12, 20)).phase)
        val menstrual = CycleEngine.evaluate(settings, LocalDate.of(2026, 12, 2))
        assertTrue(menstrual.impact.fatigueMultiplier > 1.0)
        assertTrue(menstrual.impact.restMultiplier > 1.0)
        val follicular = CycleEngine.evaluate(settings, LocalDate.of(2026, 12, 10))
        assertTrue(follicular.impact.performanceFactor > 1.0)
        assertTrue(follicular.impact.fatigueMultiplier < 1.0)
    }

    @Test
    fun computesPregnancyTrimesters() {
        val pregnant = CycleSettings(
            enabled = true,
            pregnancy = true,
            pregnancyStart = LocalDate.of(2026, 1, 1),
        )
        assertEquals(CyclePhase.PREGNANCY_FIRST, CycleEngine.evaluate(pregnant, LocalDate.of(2026, 2, 1)).phase)
        assertEquals(CyclePhase.PREGNANCY_SECOND, CycleEngine.evaluate(pregnant, LocalDate.of(2026, 5, 1)).phase)
        assertEquals(CyclePhase.PREGNANCY_THIRD, CycleEngine.evaluate(pregnant, LocalDate.of(2026, 10, 1)).phase)
        val first = CycleEngine.evaluate(pregnant, LocalDate.of(2026, 2, 1))
        assertTrue(first.impact.fatigueMultiplier > 1.0)
        assertTrue(first.impact.performanceFactor < 1.0)
    }

    @Test
    fun cycleFatigueMultiplierAdjustsRecovery() {
        val now = Instant.parse("2026-12-18T12:00:00Z")
        val input = RecoverySetInput(now, 10, 1, null, false, false, "quadriceps", 1.0)
        val normal = RecoveryEngine.computeMuscleRecovery(
            now, listOf("quadriceps"), listOf(input), emptyList(), emptyMap(), null,
        ).getValue("quadriceps")
        val menstrual = RecoveryEngine.computeMuscleRecovery(
            now, listOf("quadriceps"), listOf(input), emptyList(), emptyMap(), null,
            cycleFatigueMultiplier = 1.10,
        ).getValue("quadriceps")
        assertTrue(menstrual.recoveryPercent < normal.recoveryPercent)
    }
}
