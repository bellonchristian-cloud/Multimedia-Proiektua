package eus.christian.myapplication

import eus.christian.myapplication.domain.engine.StrengthEvolutionEngine
import eus.christian.myapplication.domain.engine.StrengthEvolutionInput
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrengthEvolutionEngineTest {
    @Test
    fun groupsSetsBySessionAndComputesBestMarksVolumeAndDelta() {
        val day1 = LocalDate.of(2026, 12, 1)
        val day2 = LocalDate.of(2026, 12, 5)
        val day3 = LocalDate.of(2026, 12, 8)
        val rows = listOf(
            StrengthEvolutionInput("s1", day1, 100.0, 5, rir = 0),
            StrengthEvolutionInput("s1", day1, 90.0, 8, rir = 1),
            StrengthEvolutionInput("s2", day2, 100.0, 6, rir = 0),
            StrengthEvolutionInput("s3", day3, 95.0, 5, rir = 0),
        )
        val points = StrengthEvolutionEngine.points(rows, bodyWeightKg = 80.0)
        assertEquals(3, points.size)

        val first = points[0]
        assertEquals(day1, first.localDate)
        assertEquals(100.0, first.bestWeightKg, 0.001)
        assertEquals(5, first.bestWeightReps)
        assertEquals(8, first.bestReps)
        assertEquals(90.0, first.weightKg, 0.001)
        assertEquals(8, first.reps)
        assertEquals(117.0, first.e1rmKg, 0.001)
        assertEquals(1220.0, first.volumeKg, 0.001)
        assertEquals(2, first.setCount)
        assertNull(first.deltaKg)

        val second = points[1]
        assertEquals(120.0, second.e1rmKg, 0.001)
        assertEquals(3.0, second.deltaKg!!, 0.001)
        assertEquals(600.0, second.volumeKg, 0.001)

        val third = points[2]
        assertTrue(third.e1rmKg < 120.0)
        assertEquals(third.e1rmKg - 120.0, third.deltaKg!!, 0.001)
    }

    @Test
    fun bodyWeightAndPerSideSetsUseEffectiveLoadAndTotalReps() {
        val day = LocalDate.of(2026, 12, 10)
        val bodyWeight = StrengthEvolutionEngine.points(
            listOf(StrengthEvolutionInput("s1", day, 10.0, 5, equipment = "body weight")),
            bodyWeightKg = 80.0,
        ).single()
        assertEquals(90.0, bodyWeight.bestWeightKg, 0.001)
        assertEquals(105.0, bodyWeight.e1rmKg, 0.001)
        assertEquals(450.0, bodyWeight.volumeKg, 0.001)

        val perSide = StrengthEvolutionEngine.points(
            listOf(
                StrengthEvolutionInput(
                    sessionId = "s2",
                    localDate = day,
                    weightKg = 100.0,
                    reps = 5,
                    repsRight = 6,
                    isPerSide = true,
                ),
            ),
            bodyWeightKg = null,
        ).single()
        assertEquals(6, perSide.reps)
        assertEquals(120.0, perSide.e1rmKg, 0.001)
        assertEquals(1100.0, perSide.volumeKg, 0.001)
    }

    @Test
    fun limitsDisplayedSessionsToTheLatestWindow() {
        val rows = (1..15).map { index ->
            StrengthEvolutionInput(
                sessionId = "s$index",
                localDate = LocalDate.of(2026, 12, 1).plusDays(index.toLong()),
                weightKg = 50.0 + index,
                reps = 5,
            )
        }
        val points = StrengthEvolutionEngine.points(rows, bodyWeightKg = null, maxSessions = 12)
        assertEquals(12, points.size)
        assertEquals(LocalDate.of(2026, 12, 5), points.first().localDate)
        assertEquals(LocalDate.of(2026, 12, 16), points.last().localDate)
    }

    @Test
    fun ignoresSetsWithoutPositiveRepsOrLoad() {
        val points = StrengthEvolutionEngine.points(
            listOf(
                StrengthEvolutionInput("s1", LocalDate.of(2026, 12, 1), null, 5),
                StrengthEvolutionInput("s1", LocalDate.of(2026, 12, 1), 50.0, 0),
                StrengthEvolutionInput("s1", LocalDate.of(2026, 12, 1), 0.0, 8),
            ),
            bodyWeightKg = null,
        )
        assertTrue(points.isEmpty())
    }
}
