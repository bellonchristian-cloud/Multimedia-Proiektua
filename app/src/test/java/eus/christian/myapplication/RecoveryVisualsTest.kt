package eus.christian.myapplication

import androidx.compose.ui.graphics.Color
import eus.christian.myapplication.feature.recovery.recoveryColorForPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryVisualsTest {
    private val fatigued = Color(0xFFC0392B)
    private val partial = Color(0xFF9A6A12)
    private val recovered = Color(0xFF3D7A52)
    private val empty = Color(0xFFE9E4DE)

    private fun colorAt(percent: Double): Color = recoveryColorForPercent(
        percent,
        fatigued,
        partial,
        recovered,
        empty,
    )

    @Test
    fun recoveryColorIsContinuousAndLeavesFullGreenForNearHundred() {
        assertEquals(fatigued, colorAt(0.0))
        assertEquals(partial, colorAt(50.0))
        assertEquals(recovered, colorAt(100.0))
        assertEquals(empty, colorAt(Double.NaN))

        val at25 = colorAt(25.0)
        val at75 = colorAt(75.0)
        val at90 = colorAt(90.0)
        val at98 = colorAt(98.0)
        assertNotEquals(at25, at75)
        assertNotEquals(at75, at90)
        assertNotEquals(at90, at98)
        assertNotEquals(recovered, at90)
        assertTrue(at90 != at98)
    }
}
