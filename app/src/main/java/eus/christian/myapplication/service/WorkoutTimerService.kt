package eus.christian.myapplication.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import eus.christian.myapplication.MainActivity
import eus.christian.myapplication.R
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.datastore.WorkoutTimerSnapshot
import eus.christian.myapplication.domain.model.ThemeMode
import eus.christian.myapplication.domain.repository.WorkoutRepository
import java.time.Instant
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
import kotlinx.coroutines.flow.first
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
    @Inject lateinit var workoutRepository: WorkoutRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var foregroundStarted = false
    private var expiredRestSinceMs: Long? = null
    private var badgeTypeface: Typeface? = null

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
            ACTION_COMPLETE_SET -> scope.launch {
                completeActiveSetFromNotification()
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
            val themeMode = runBlocking {
                runCatching { preferences.themeMode.first() }.getOrDefault(ThemeMode.SYSTEM)
            }
            val notification = if (snapshot?.sessionId != null) {
                buildNotification(snapshot, System.currentTimeMillis(), themeMode)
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
                combine(
                    preferences.workoutTimer,
                    preferences.themeMode,
                    tickerFlow(),
                ) { snapshot, themeMode, nowMs -> Triple(snapshot, themeMode, nowMs) }
                    .collect { (snapshot, themeMode, nowMs) ->
                        if (snapshot.sessionId == null) {
                            stopServiceWork()
                            return@collect
                        }
                        notifyIfAllowed(buildNotification(snapshot, nowMs, themeMode))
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

    private suspend fun completeActiveSetFromNotification() {
        val snapshot = preferences.readWorkoutTimer()
        val sessionId = snapshot.sessionId ?: return
        val setId = snapshot.activeSetId ?: return
        val detail = workoutRepository.getSessionDetail(sessionId) ?: return
        val exerciseData = detail.exercises.firstOrNull { ex -> ex.sets.any { it.set.id == setId } } ?: return
        val setData = exerciseData.sets.firstOrNull { it.set.id == setId } ?: return
        val nowMs = System.currentTimeMillis()
        if (snapshot.sessionPaused) {
            preferences.toggleWorkoutPause(nowMs)
        }
        preferences.clearActiveRest()
        val weight = snapshot.weightKg ?: setData.log?.weightKg ?: setData.set.targetWeightKg
        val reps = snapshot.reps ?: setData.log?.reps ?: setData.set.repMax
        val repsRight = if (setData.set.isPerSide) {
            setData.log?.repsRight ?: reps
        } else {
            null
        }
        val rir = setData.log?.rir ?: setData.set.targetRir
        workoutRepository.logSet(
            setId = setId,
            weightKg = weight,
            reps = reps,
            rir = rir,
            completed = true,
            now = Instant.now(),
            notes = setData.log?.notes,
            repsRight = repsRight,
        )
        val updated = workoutRepository.getSessionDetail(sessionId) ?: detail
        val currentIndex = updated.exercises.indexOfFirst { it.exercise.id == exerciseData.exercise.id }
            .coerceAtLeast(0)
        val chosen = updated.exercises.getOrNull(currentIndex)
            ?.takeIf { ex -> ex.sets.any { it.log?.completed != true } }
            ?: updated.exercises.drop(currentIndex + 1)
                .firstOrNull { ex -> ex.sets.any { it.log?.completed != true } }
            ?: updated.exercises.getOrNull(currentIndex)
            ?: updated.exercises.firstOrNull()
        if (chosen != null) {
            val chosenIndex = updated.exercises.indexOfFirst { it.exercise.id == chosen.exercise.id }
            val activeSet = chosen.sets.firstOrNull { it.log?.completed != true } ?: chosen.sets.lastOrNull()
            preferences.saveWorkoutSnapshot(
                sessionId = updated.session.id,
                sessionName = updated.session.sessionName,
                sessionStartedAtMs = updated.session.startedAt?.toEpochMilli(),
                exerciseName = chosen.displayName,
                exerciseIndex = if (chosenIndex >= 0) chosenIndex + 1 else 0,
                exerciseTotal = updated.exercises.size,
                setNumber = activeSet?.set?.let { it.setIndex + 1 } ?: 0,
                setTotal = chosen.sets.size,
                setsCompleted = chosen.sets.count { it.log?.completed == true },
                weightKg = activeSet?.let { it.log?.weightKg ?: it.set.targetWeightKg },
                reps = activeSet?.let { it.log?.reps ?: it.set.repMax },
                sessionExerciseId = chosen.exercise.id,
                activeSetId = activeSet?.set?.id,
                exerciseSegments = updated.exercises.map { it.sets.size },
                exerciseDone = updated.exercises.map { ex -> ex.sets.isNotEmpty() && ex.sets.all { it.log?.completed == true } },
                progressSets = run {
                    val previous = updated.exercises.take(chosenIndex.coerceAtLeast(0)).sumOf { it.sets.size }
                    val sets = chosen.sets
                    val pendingIndex = sets.indexOfFirst { it.log?.completed != true }
                    previous + if (pendingIndex >= 0) pendingIndex else sets.size
                },
            )
        }
        val restSec = setData.set.restSec ?: exerciseData.exercise.restSec
        if (restSec > 0) {
            preferences.saveActiveRest(
                sessionId = sessionId,
                endEpochMs = System.currentTimeMillis() + restSec * 1000L,
                totalSec = restSec,
                setNumber = setData.set.setIndex + 1,
                setTotal = exerciseData.sets.size,
                reps = reps,
                weightKg = weight,
            )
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

    private fun buildNotification(
        snapshot: WorkoutTimerSnapshot,
        nowMs: Long,
        themeMode: ThemeMode,
    ): android.app.Notification {
        val openApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_WORKOUT, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (Build.VERSION.SDK_INT >= 36) {
            return buildProgressNotification(snapshot, nowMs, themeMode, openApp)
        }
        val resting = snapshot.isResting
        val remainingMs = snapshot.restRemainingMsAt(nowMs)
        val setNumber = (if (resting) snapshot.restSetNumber else snapshot.setNumber).coerceAtLeast(1)
        val setTotal = if (resting) snapshot.restSetTotal else snapshot.setTotal
        val setReps = if (resting) snapshot.restReps else snapshot.reps
        val setWeight = if (resting) snapshot.restWeightKg else snapshot.weightKg
        val details = buildList {
            if (setTotal > 0) {
                add(getString(R.string.workout_notification_set_progress, setNumber, setTotal))
            }
            if (setReps != null) {
                val weightText = setWeight?.let { " × ${formatWeight(it)} kg" } ?: ""
                add("$setReps$weightText")
            }
        }
        val status = when {
            snapshot.sessionPaused && resting -> getString(R.string.workout_notification_paused) + " · ${formatDuration(remainingMs)}"
            snapshot.sessionPaused -> getString(R.string.workout_notification_paused) + " · ${formatDuration(snapshot.elapsedMsAt(nowMs))}"
            resting -> getString(R.string.workout_notification_resting)
            else -> null
        }
        val statusLine = listOfNotNull(status)
            .plus(details)
            .joinToString(" · ")
            .ifBlank { getString(R.string.workout_notification_active) }
        val exerciseName = snapshot.exerciseName.ifBlank { snapshot.sessionName }
        val title = if (snapshot.exerciseIndex > 0 && snapshot.exerciseTotal > 0) {
            "${getString(R.string.app_name)} ${snapshot.exerciseIndex}/${snapshot.exerciseTotal}"
        } else {
            getString(R.string.app_name)
        }
        val timerText = if (resting) {
            formatDuration(remainingMs)
        } else {
            formatElapsed(snapshot.elapsedMsAt(nowMs))
        }
        val style = notificationStyle(themeMode)
        val statusColor = when {
            snapshot.sessionPaused -> style.pausedColor
            resting -> style.restingColor
            else -> style.activeColor
        }
        val progressSegments = 8
        val completedSets = if (setTotal > 0) snapshot.setsCompleted.coerceIn(0, setTotal) else 0
        val filledSegments = if (setTotal > 0) {
            ((completedSets.toFloat() / setTotal.toFloat()) * progressSegments).roundToInt()
                .coerceIn(0, progressSegments)
        } else {
            0
        }
        val fullViews = RemoteViews(packageName, R.layout.notification_workout_timer).apply {
            setInt(R.id.notif_root, "setBackgroundResource", style.cardRes)
            setOnClickPendingIntent(R.id.notif_root, openApp)
            setTextViewText(R.id.notif_title, title)
            setTextViewText(R.id.notif_exercise, exerciseName.ifBlank { snapshot.sessionName })
            setTextViewText(R.id.notif_status, statusLine)
            setTextViewText(R.id.notif_timer, timerText)
            setTextColor(R.id.notif_title, style.secondaryColor)
            setTextColor(R.id.notif_exercise, style.primaryColor)
            setTextColor(R.id.notif_status, statusColor)
            setTextColor(R.id.notif_timer, style.timerTextColor)
            setInt(R.id.notif_timer, "setBackgroundResource", style.badgeRes)
            if (setTotal > 0) {
                setViewVisibility(R.id.notif_progress_row, View.VISIBLE)
                val segmentIds = intArrayOf(
                    R.id.notif_segment_0, R.id.notif_segment_1, R.id.notif_segment_2, R.id.notif_segment_3,
                    R.id.notif_segment_4, R.id.notif_segment_5, R.id.notif_segment_6, R.id.notif_segment_7,
                )
                segmentIds.forEachIndexed { index, id ->
                    setInt(id, "setBackgroundResource", if (index < filledSegments) style.segmentOnRes else style.segmentOffRes)
                }
            } else {
                setViewVisibility(R.id.notif_progress_row, View.GONE)
            }
            setInt(R.id.notif_action_sep1, "setBackgroundColor", style.dividerColor)
            setInt(R.id.notif_action_sep2, "setBackgroundColor", style.dividerColor)
            setViewVisibility(R.id.notif_action_adjust, View.VISIBLE)
            setViewVisibility(R.id.notif_action_sep1, View.VISIBLE)
            if (resting) {
                setViewVisibility(R.id.notif_action_skip, View.VISIBLE)
                setViewVisibility(R.id.notif_action_sep2, View.VISIBLE)
                setTextViewText(R.id.notif_action_adjust, getString(R.string.workout_notification_adjust_rest))
                setTextViewText(R.id.notif_action_skip, getString(R.string.workout_notification_skip_rest))
                setOnClickPendingIntent(R.id.notif_action_adjust, serviceAction(ACTION_ADJUST_REST, 10))
                setOnClickPendingIntent(R.id.notif_action_skip, serviceAction(ACTION_SKIP_REST, 11))
            } else {
                setViewVisibility(R.id.notif_action_skip, View.GONE)
                setViewVisibility(R.id.notif_action_sep2, View.GONE)
                setTextViewText(R.id.notif_action_adjust, getString(R.string.workout_notification_complete_set))
                setOnClickPendingIntent(R.id.notif_action_adjust, serviceAction(ACTION_COMPLETE_SET, 13))
            }
            setTextColor(R.id.notif_action_adjust, style.primaryColor)
            setTextColor(R.id.notif_action_skip, style.primaryColor)
            setTextColor(R.id.notif_action_pause, style.primaryColor)
            setTextViewText(
                R.id.notif_action_pause,
                (if (snapshot.sessionPaused) "▶ " else "❚❚ ") +
                    getString(
                        if (snapshot.sessionPaused) R.string.workout_notification_resume
                        else R.string.workout_notification_pause,
                    ),
            )
            setOnClickPendingIntent(R.id.notif_action_pause, serviceAction(ACTION_TOGGLE_PAUSE, 12))
        }
        val builder = NotificationCompat.Builder(this, NotificationChannels.WORKOUT_TIMER)
            .setSmallIcon(R.drawable.ic_stat_workout)
            .setCustomContentView(fullViews)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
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

    private fun parseSegments(snapshot: WorkoutTimerSnapshot): List<Int> {
        val parsed = snapshot.exerciseSegmentsCsv.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }
        return parsed.ifEmpty {
            val total = snapshot.exerciseTotal.coerceAtLeast(1)
            List(total) { 1 }
        }
    }

    private fun parseDone(csv: String): List<Boolean> =
        csv.split(',').map { it.trim() == "1" }

    @RequiresApi(36)
    private fun buildProgressNotification(
        snapshot: WorkoutTimerSnapshot,
        nowMs: Long,
        themeMode: ThemeMode,
        openApp: PendingIntent,
    ): Notification {
        val palette = notificationStyle(themeMode)
        val resting = snapshot.isResting
        val paused = snapshot.sessionPaused
        val remainingMs = snapshot.restRemainingMsAt(nowMs)
        val setNumber = (if (resting) snapshot.restSetNumber else snapshot.setNumber).coerceAtLeast(1)
        val setTotal = if (resting) snapshot.restSetTotal else snapshot.setTotal
        val setReps = if (resting) snapshot.restReps else snapshot.reps
        val setWeight = if (resting) snapshot.restWeightKg else snapshot.weightKg
        val accent = if (paused) palette.pausedColor else palette.activeColor
        val detail = if (paused) {
            getString(R.string.workout_notification_paused)
        } else {
            buildList {
                if (setTotal > 0) add(getString(R.string.workout_notification_set_progress, setNumber, setTotal))
                if (setReps != null) {
                    val weightText = setWeight?.let { " × ${formatWeight(it)} kg" } ?: ""
                    add("$setReps$weightText")
                }
            }.joinToString(" · ")
        }
        val contentText = if (resting && !paused) {
            getString(R.string.workout_notification_resting) + (if (detail.isBlank()) "" else " · $detail")
        } else {
            detail
        }
        val timerText = if (resting) formatDuration(remainingMs) else formatElapsed(snapshot.elapsedMsAt(nowMs))
        val builder = Notification.Builder(this, NotificationChannels.WORKOUT_TIMER)
            .setSmallIcon(R.drawable.ic_stat_workout)
            .setSubText(if (snapshot.exerciseTotal > 0) "${snapshot.exerciseIndex}/${snapshot.exerciseTotal}" else null)
            .setColor(accent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_WORKOUT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(openApp)
        val exerciseName = snapshot.exerciseName.ifBlank { snapshot.sessionName }
        builder.setContentTitle(exerciseName)
        builder.setContentText(contentText)
        builder.setShowWhen(false)
        val badgeFill = if (paused) palette.pausedColor else palette.activeColor
        builder.setLargeIcon(timerBadgeIcon(timerText, badgeFill, palette.timerTextColor))
        val actions = buildList {
            if (paused) {
                add("▶  " + getString(R.string.workout_notification_resume) to ACTION_TOGGLE_PAUSE)
            } else {
                if (resting) {
                    add("+15 s" to ACTION_ADJUST_REST)
                    add(getString(R.string.workout_notification_skip_rest) + "  ›" to ACTION_SKIP_REST)
                } else if (setTotal > 0 && snapshot.setsCompleted < setTotal) {
                    add(getString(R.string.workout_notification_complete_set) to ACTION_COMPLETE_SET)
                }
                add("❚❚  " + getString(R.string.workout_notification_pause) to ACTION_TOGGLE_PAUSE)
            }
        }
        actions.forEachIndexed { index, (label, action) ->
            builder.addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_stat_workout),
                    label,
                    serviceAction(action, 10 + index),
                ).build(),
            )
        }
        val progressStyle = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressTrackerIcon(Icon.createWithResource(this, R.drawable.ic_live_tracker))
        val segments = parseSegments(snapshot)
        val doneFlags = parseDone(snapshot.exerciseDoneCsv)
        val validSegments = segments.withIndex().filter { it.value > 0 }
        if (validSegments.isNotEmpty()) {
            progressStyle.setProgressSegments(
                validSegments.map { (index, value) ->
                    val finished = doneFlags.getOrElse(index) { false } && !paused
                    Notification.ProgressStyle.Segment(value).setColor(
                        if (finished) palette.restingColor else accent,
                    )
                },
            )
            val max = validSegments.sumOf { it.value }
            progressStyle.setProgress(snapshot.progressSets.coerceIn(0, max))
        }
        builder.setStyle(progressStyle)
        builder.extras.putBoolean("android.requestPromotedOngoing", true)
        val shortText = when {
            paused -> "❚❚"
            resting -> timerText
            setTotal > 0 -> "$setNumber/$setTotal"
            else -> null
        }
        if (shortText != null) {
            builder.setShortCriticalText(shortText)
        }
        return builder.build()
    }

    private fun timerBadgeIcon(text: String, fill: Int, ink: Int): Icon {
        val width = 320
        val height = 180
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val inset = 8f
        val radius = (height - inset * 2) / 2f
        paint.color = fill
        canvas.drawRoundRect(RectF(inset, inset, width - inset, height - inset), radius, radius, paint)
        paint.color = ink
        paint.typeface = badgeTypeface ?: runCatching {
            val font = resources.getFont(R.font.nunito_variable)
            Typeface.create(font, Typeface.BOLD)
        }.getOrNull().also { badgeTypeface = it } ?: Typeface.DEFAULT_BOLD
        paint.textSize = height * 0.56f
        val digitWidth = (0..9).maxOf { paint.measureText(it.toString()) }
        fun charWidth(ch: Char): Float = if (ch.isDigit()) digitWidth else paint.measureText(ch.toString())
        var totalWidth = text.sumOf { charWidth(it).toDouble() }.toFloat()
        val room = (width - inset * 2) * 0.8f
        if (totalWidth > room && totalWidth > 0f) {
            val k = room / totalWidth
            paint.textSize *= k
            totalWidth *= k
        }
        val metrics = paint.fontMetrics
        val y = height / 2f - (metrics.ascent + metrics.descent) / 2f
        var x = (width - totalWidth) / 2f
        paint.textAlign = Paint.Align.CENTER
        for (ch in text) {
            val w = if (ch.isDigit()) digitWidth else paint.measureText(ch.toString())
            canvas.drawText(ch.toString(), x + w / 2f, y, paint)
            x += w
        }
        return Icon.createWithBitmap(bitmap)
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
        const val ACTION_COMPLETE_SET = "eus.christian.myapplication.action.COMPLETE_SET"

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

private data class NotificationStyle(
    val cardRes: Int,
    val badgeRes: Int,
    val segmentOnRes: Int,
    val segmentOffRes: Int,
    val primaryColor: Int,
    val secondaryColor: Int,
    val timerTextColor: Int,
    val activeColor: Int,
    val restingColor: Int,
    val pausedColor: Int,
    val dividerColor: Int,
)

private fun WorkoutTimerService.notificationStyle(themeMode: ThemeMode): NotificationStyle {
    val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> night
    }
    return when {
        themeMode == ThemeMode.AMOLED -> NotificationStyle(
            cardRes = R.drawable.bg_notification_card_amoled,
            badgeRes = R.drawable.bg_notification_badge_amoled,
            segmentOnRes = R.drawable.bg_notification_segment_on_amoled,
            segmentOffRes = R.drawable.bg_notification_segment_off_amoled,
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFF9A9A9A.toInt(),
            timerTextColor = 0xFF0A0A0A.toInt(),
            activeColor = 0xFFD9A184.toInt(),
            restingColor = 0xFF8FA377.toInt(),
            pausedColor = 0xFFE0B15A.toInt(),
            dividerColor = 0xFF3E3E3E.toInt(),
        )
        dark -> NotificationStyle(
            cardRes = R.drawable.bg_notification_card_dark,
            badgeRes = R.drawable.bg_notification_badge_dark,
            segmentOnRes = R.drawable.bg_notification_segment_on_dark,
            segmentOffRes = R.drawable.bg_notification_segment_off_dark,
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFF9A9A9A.toInt(),
            timerTextColor = 0xFF0A0A0A.toInt(),
            activeColor = 0xFFD9A184.toInt(),
            restingColor = 0xFF8FA377.toInt(),
            pausedColor = 0xFFE0B15A.toInt(),
            dividerColor = 0xFF3E3E3E.toInt(),
        )
        else -> NotificationStyle(
            cardRes = R.drawable.bg_notification_card_light,
            badgeRes = R.drawable.bg_notification_badge_light,
            segmentOnRes = R.drawable.bg_notification_segment_on_light,
            segmentOffRes = R.drawable.bg_notification_segment_off_light,
            primaryColor = 0xFF1A1713.toInt(),
            secondaryColor = 0xFF5F574F.toInt(),
            timerTextColor = 0xFFFFFFFF.toInt(),
            activeColor = 0xFF9E4E27.toInt(),
            restingColor = 0xFF3D7A52.toInt(),
            pausedColor = 0xFF9A6A12.toInt(),
            dividerColor = 0xFFE0DBD5.toInt(),
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = ((ms.coerceAtLeast(0L) + 999L) / 1000L).toInt()
    return formatClock(totalSec)
}

private fun formatElapsed(ms: Long): String =
    formatClock((ms.coerceAtLeast(0L) / 1000L).toInt())

private fun formatClock(totalSec: Int): String {
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}

private fun formatWeight(value: Double): String =
    if (kotlin.math.abs(value - value.roundToInt()) < 0.001) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", value).trimEnd('0').trimEnd('.')
    }
