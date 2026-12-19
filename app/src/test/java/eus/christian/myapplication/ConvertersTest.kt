package eus.christian.myapplication

import eus.christian.myapplication.core.database.Converters
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.ThemeMode
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun instantRoundTrip() {
        val instant = Instant.parse("2026-12-18T20:10:00Z")
        assertEquals(instant, converters.longToInstant(converters.instantToLong(instant)))
        assertNull(converters.instantToLong(null))
    }

    @Test
    fun localDateRoundTrip() {
        val date = LocalDate.of(2026, 12, 18)
        assertEquals(date, converters.stringToLocalDate(converters.localDateToString(date)))
    }

    @Test
    fun stringListRoundTrip() {
        val list = listOf("pectorals", "triceps", "deltoids")
        val encoded = converters.stringListToJson(list)
        assertEquals(list, converters.jsonToStringList(encoded))
    }

    @Test
    fun enumsRoundTrip() {
        assertEquals(OccurrenceStatus.SKIPPED_JUSTIFIED, converters.stringToOccurrenceStatus(converters.occurrenceStatusToString(OccurrenceStatus.SKIPPED_JUSTIFIED)))
        assertEquals(ScheduleType.CYCLIC_ROTATION, converters.stringToScheduleType(converters.scheduleTypeToString(ScheduleType.CYCLIC_ROTATION)))
        assertEquals(ThemeMode.AMOLED, converters.stringToThemeMode(converters.themeModeToString(ThemeMode.AMOLED)))
        assertNull(converters.stringToScheduleType("UNKNOWN"))
    }
}
