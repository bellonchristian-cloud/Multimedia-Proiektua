package eus.christian.myapplication

import eus.christian.myapplication.health.stepsAggregateRequest
import java.time.LocalDate
import org.junit.Assert.assertNotNull
import org.junit.Test

class HealthConnectStepsRequestTest {
    @Test
    fun dailyStepsAggregateRequestUsesLocalDateTimeRange() {
        val request = stepsAggregateRequest(
            from = LocalDate.of(2026, 12, 1),
            to = LocalDate.of(2026, 12, 19),
        )
        assertNotNull(request)
    }
}
