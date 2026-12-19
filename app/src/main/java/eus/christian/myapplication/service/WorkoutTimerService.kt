package eus.christian.myapplication.service

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import eus.christian.myapplication.MainActivity
import eus.christian.myapplication.R
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.datastore.WorkoutTimerSnapshot
import java.util.Locale
import kotlin.math.roundToInt
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Servicio en primer plano que mantiene viva la sesión activa aunque la app quede en segundo plano
 * y muestra una notificación persistente con cronómetro/descanso y controles (aunque el proceso de
 * la UI muera, el estado se reconstruye desde DataStore).
 */
@AndroidEntryPoint
class WorkoutTimerService : Service() {
    @Inject lateinit var preferences: AppPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var foregroundStarted = false
    private var expiredRestSinceMs: Long? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceWork()
                return START_NOT_STICKY
            }
            ACTION_ADJUST_REST -> scope.launch {
                preferences.adjustActiveRest(15_000L, System.currentTimeMillis())
            }
            ACTION_SKIP_REST -> scope.launch {
                preferences.clearActiveRest()
            }
            ACTION_TOGGLE_PAUSE -> scope.launch {
                preferences.toggleWorkoutPause(System.currentTimeMillis())
            }
        }
        startForegroundIfNeeded()
        return START_STICKY
    }

    private fun startForegroundIfNeeded() {
        if (!foregroundStarted) {
            val snapshot = runBlocking {
                runCatching { preferences.readWorkoutTimer() }.getOrNull()
            }
            val notification = if (snapshot?.sessionId != null) {
                buildNotification(snapshot, System.currentTimeMillis())
            } else {
                buildWaitingNotification()
            }
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            foregroundStarted = true
        }
        if (observeJob?.isActive != true) {
            observeJob = scope.launch {
                combine(preferences.workoutTimer, tickerFlow()) { snapshot, nowMs -> snapshot to nowMs }
                    .collect { (snapshot, nowMs) ->
                        if (snapshot.sessionId == null) {
                            stopServiceWork()
                            return@collect
                        }
                        notifyIfAllowed(buildNotification(snapshot, nowMs))
                        if (snapshot.isResting && !snapshot.sessionPaused) {
                            val remaining = snapshot.restRemainingMsAt(nowMs)
                            if (remaining <= 0L && snapshot.restEndMs != null) {
                                // Deja un margen breve para que el ViewModel en primer plano
                                // reproduzca sonido/vibración; si el proceso murió, limpia aquí.
                                val expiredSince = expiredRestSinceMs ?: nowMs.also { expiredRestSinceMs = it }
                                if (nowMs - expiredSince >= 2_000L) {
                                    preferences.clearActiveRest()
                                }
                            } else {
                                expiredRestSinceMs = null
                            }
                        } else {
                            expiredRestSinceMs = null
                        }
                    }
            }
        }
    }

    private fun tickerFlow() = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000)
        }
    }

    private fun notifyIfAllowed(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildWaitingNotification(): android.app.Notification {
        val openApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, NotificationChannels.WORKOUT_TIMER)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(getString(R.string.channel_timer_name))
            .setContentText(getString(R.string.channel_timer_active))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(R.string.channel_timer_active)))
            .build()
    }

    private fun buildNotification(snapshot: WorkoutTimerSnapshot, nowMs: Long): android.app.Notification {
        val openApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val resting = snapshot.isResting
        val remainingMs = snapshot.restRemainingMsAt(nowMs)
        val status = when {
            snapshot.sessionPaused -> getString(R.string.workout_notification_paused)
            resting -> getString(R.string.workout_notification_resting)
            else -> getString(R.string.workout_notification_active)
        }
        val setNumber = if (resting) snapshot.restSetNumber else snapshot.setNumber
        val setTotal = if (resting) snapshot.restSetTotal else snapshot.setTotal
        val setReps = if (resting) snapshot.restReps else snapshot.reps
        val setWeight = if (resting) snapshot.restWeightKg else snapshot.weightKg
        val details = buildList {
            if (setTotal > 0) add(getString(R.string.workout_notification_set_progress, setNumber.coerceAtLeast(1), setTotal))
            if (setReps != null) {
                val weightText = setWeight?.let { " × ${formatWeight(it)} kg" } ?: ""
                add("$setReps$weightText")
            }
        }
        val pausedDuration = when {
            resting && snapshot.sessionPaused -> " · ${formatDuration(remainingMs)}"
            !resting && snapshot.sessionPaused -> " · ${formatDuration(snapshot.elapsedMsAt(nowMs))}"
            else -> ""
        }
        val statusLine = buildString {
            append(status)
            append(pausedDuration)
            if (details.isNotEmpty()) {
                append(" · ")
                append(details.joinToString(" · "))
            }
        }
        val exerciseName = snapshot.exerciseName.ifBlank { snapshot.sessionName }
        val bigText = buildString {
            if (exerciseName.isNotBlank()) {
                append(exerciseName)
                append('\n')
            }
            append(statusLine)
        }
        val title = buildString {
            append(getString(R.string.app_name))
            if (snapshot.exerciseIndex > 0 && snapshot.exerciseTotal > 0) {
                append(" ${snapshot.exerciseIndex}/${snapshot.exerciseTotal}")
            } else if (snapshot.sessionName.isNotBlank()) {
                append(" · ${snapshot.sessionName}")
            }
        }
        val builder = NotificationCompat.Builder(this, NotificationChannels.WORKOUT_TIMER)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(if (exerciseName.isBlank()) statusLine else "$exerciseName · $statusLine")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (setTotal > 0) {
            builder.setProgress(setTotal, snapshot.setsCompleted.coerceIn(0, setTotal), false)
        }
        if (!snapshot.sessionPaused) {
            if (resting && snapshot.restEndMs != null) {
                builder
                    .setShowWhen(true)
                    .setWhen(snapshot.restEndMs)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
            } else if (!resting) {
                val baseMs = snapshot.sessionStartedAtMs ?: (nowMs - snapshot.elapsedMsAt(nowMs))
                builder
                    .setShowWhen(true)
                    .setWhen(baseMs + snapshot.sessionPausedTotalMs)
                    .setUsesChronometer(true)
            }
        } else {
            builder.setShowWhen(false)
        }
        if (resting) {
            builder.addAction(
                R.drawable.ic_notification_plus,
                getString(R.string.workout_notification_adjust_rest),
                serviceAction(ACTION_ADJUST_REST, 10),
            )
            builder.addAction(
                R.drawable.ic_notification_skip,
                getString(R.string.workout_notification_skip_rest),
                serviceAction(ACTION_SKIP_REST, 11),
            )
        }
        val paused = snapshot.sessionPaused
        builder.addAction(
            if (paused) R.drawable.ic_notification_play else R.drawable.ic_notification_pause,
            getString(if (paused) R.string.workout_notification_resume else R.string.workout_notification_pause),
            serviceAction(ACTION_TOGGLE_PAUSE, 12),
        )
        return builder.build()
    }

    private fun serviceAction(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, WorkoutTimerService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun stopServiceWork() {
        observeJob?.cancel()
        observeJob = null
        foregroundStarted = false
        runCatching { NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        observeJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = 1002
        const val ACTION_STOP = "eus.christian.myapplication.action.STOP_TIMER"
        const val ACTION_ADJUST_REST = "eus.christian.myapplication.action.ADJUST_REST"
        const val ACTION_SKIP_REST = "eus.christian.myapplication.action.SKIP_REST"
        const val ACTION_TOGGLE_PAUSE = "eus.christian.myapplication.action.TOGGLE_PAUSE"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, WorkoutTimerService::class.java),
            )
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, WorkoutTimerService::class.java).setAction(ACTION_STOP),
                )
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = ((ms.coerceAtLeast(0L) + 999L) / 1000L).toInt()
    val minutes = totalSec / 60
    val seconds = totalSec % 60
    return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
}

private fun formatWeight(value: Double): String =
    if (kotlin.math.abs(value - value.roundToInt()) < 0.001) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", value).trimEnd('0').trimEnd('.')
    }
