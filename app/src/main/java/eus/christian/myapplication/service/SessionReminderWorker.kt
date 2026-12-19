package eus.christian.myapplication.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import eus.christian.myapplication.MainActivity
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.repository.WorkoutRepository as WorkoutRepositoryContract
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SessionReminderEntryPoint {
    fun workoutRepository(): WorkoutRepositoryContract
    fun appClock(): AppClock
}

internal fun pendingSessionOccurrences(
    occurrences: List<ScheduledOccurrenceEntity>,
    activeSession: WorkoutSessionEntity?,
): List<ScheduledOccurrenceEntity> {
    if (activeSession != null) return emptyList()
    return occurrences.filter {
        it.stepType != StepType.REST && it.status == OccurrenceStatus.PLANNED
    }
}

class SessionReminderWorker(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {
    override fun doWork(): Result {
        val context = applicationContext
        val preferences = AppPreferences(context)
        return runCatching {
            val enabled = runBlocking { preferences.sessionReminderEnabled.first() }
            if (!enabled) {
                cancelNotification(context)
                return Result.success()
            }
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                SessionReminderEntryPoint::class.java,
            )
            val repository = entryPoint.workoutRepository()
            val clock = entryPoint.appClock()
            val today = clock.today()
            val planned = runBlocking {
                repository.ensureSchedule(today)
                pendingSessionOccurrences(
                    occurrences = repository.getTodayOccurrences(today),
                    activeSession = repository.getActiveSession(),
                )
            }
            if (planned.isEmpty()) {
                cancelNotification(context)
                return Result.success()
            }
            NotificationChannels.create(context)
            val openApp = PendingIntent.getActivity(
                context,
                3,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = if (planned.size == 1) {
                context.getString(R.string.session_reminder_text_one)
            } else {
                context.getString(R.string.session_reminder_text_many, planned.size)
            }
            val notification = NotificationCompat.Builder(context, NotificationChannels.SESSION_REMINDER)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(context.getString(R.string.session_reminder_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Sin permiso POST_NOTIFICATIONS: se ignora silenciosamente.
            }
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        const val NOTIFICATION_ID = 3002

        fun cancelNotification(context: Context) {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }
}

object SessionReminderScheduler {
    private const val WORK_NAME = "session_daily_reminder"

    fun schedule(context: Context, hour: Int = 18) {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val delayMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(1000L)
        val request = PeriodicWorkRequestBuilder<SessionReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        SessionReminderWorker.cancelNotification(context)
    }
}
