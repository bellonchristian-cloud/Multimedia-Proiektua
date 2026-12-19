package eus.christian.myapplication.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HealthConnectManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(MenstruationPeriodRecord::class),
    )

    fun isAvailable(): Boolean = runCatching {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }.getOrDefault(false)

    suspend fun hasReadPermission(): Boolean = runCatching {
        if (!isAvailable()) return@runCatching false
        val client = HealthConnectClient.getOrCreate(context)
        client.permissionController.getGrantedPermissions().containsAll(requiredPermissions)
    }.getOrDefault(false)

    suspend fun readPeriodStarts(now: Instant = Instant.now()): List<LocalDate> = runCatching {
        val client = HealthConnectClient.getOrCreate(context)
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = MenstruationPeriodRecord::class,
                timeRangeFilter = TimeRangeFilter.between(
                    now.minus(365, ChronoUnit.DAYS),
                    now,
                ),
                ascendingOrder = false,
            ),
        )
        response.records
            .map { it.startTime.atZone(ZoneId.systemDefault()).toLocalDate() }
            .distinct()
            .sortedDescending()
    }.getOrDefault(emptyList())
}
