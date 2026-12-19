package eus.christian.myapplication.core.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

interface AppClock {
    fun now(): Instant
    fun today(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate = now().atZone(zoneId).toLocalDate()
}

class SystemAppClock : AppClock {
    override fun now(): Instant = Instant.now()
}
