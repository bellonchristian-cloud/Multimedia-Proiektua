package eus.christian.myapplication.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalDate
import java.time.Period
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

    val stepsPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
    )

    fun isAvailable(): Boolean = runCatching {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }.getOrDefault(false)

    suspend fun hasReadPermission(): Boolean = runCatching {
        if (!isAvailable()) return@runCatching false
        val client = HealthConnectClient.getOrCreate(context)
        client.permissionController.getGrantedPermissions().containsAll(requiredPermissions)
    }.getOrDefault(false)

    suspend fun hasStepsPermission(): Boolean = runCatching {
        if (!isAvailable()) return@runCatching false
        val client = HealthConnectClient.getOrCreate(context)
        client.permissionController.getGrantedPermissions().containsAll(stepsPermissions)
    }.getOrDefault(false)

    suspend fun readDailySteps(from: LocalDate, to: LocalDate): Map<LocalDate, Int>? {
        if (!isAvailable() || to.isBefore(from)) return null
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val rows = client.aggregateGroupByPeriod(stepsAggregateRequest(from, to))
            rows.associate { row ->
                val steps = row.result.get(StepsRecord.COUNT_TOTAL)?.toInt() ?: 0
                row.startTime.toLocalDate() to steps
            }
        }.onFailure { error ->
            Log.w(TAG, "No se pudieron leer los pasos de Health Connect", error)
        }.getOrNull()
    }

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

    companion object {
        private const val TAG = "HealthConnectManager"
    }
}

/**
 * `AggregateGroupByPeriodRequest` requiere un rango en hora local (`LocalDateTime`);
 * usar `Instant` en `TimeRangeFilter` lanza `IllegalArgumentException` en su constructor.
 */
internal fun stepsAggregateRequest(from: LocalDate, to: LocalDate): AggregateGroupByPeriodRequest =
    AggregateGroupByPeriodRequest(
        metrics = setOf(StepsRecord.COUNT_TOTAL),
        timeRangeFilter = TimeRangeFilter.between(
            from.atStartOfDay(),
            to.plusDays(1).atStartOfDay(),
        ),
        timeRangeSlicer = Period.ofDays(1),
    )
