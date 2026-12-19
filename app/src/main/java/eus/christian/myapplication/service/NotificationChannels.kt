package eus.christian.myapplication.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import eus.christian.myapplication.R

object NotificationChannels {
    @Volatile
    private var created = false

    const val STEPS = "steps_service"
    const val WORKOUT_TIMER = "workout_timer"
    const val CHECKIN_REMINDER = "checkin_reminder"
    const val SESSION_REMINDER = "session_reminder"
    const val GENERAL = "general"

    fun create(context: Context) {
        if (created || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val low = NotificationManager.IMPORTANCE_LOW
        val default = NotificationManager.IMPORTANCE_DEFAULT

        manager.createNotificationChannel(
            NotificationChannel(STEPS, context.getString(R.string.channel_steps_name), low).apply {
                description = context.getString(R.string.channel_steps_description)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(WORKOUT_TIMER, context.getString(R.string.channel_timer_name), default).apply {
                description = context.getString(R.string.channel_timer_description)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHECKIN_REMINDER, context.getString(R.string.channel_checkin_name), default).apply {
                description = context.getString(R.string.channel_checkin_description)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(SESSION_REMINDER, context.getString(R.string.channel_session_name), default).apply {
                description = context.getString(R.string.channel_session_description)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(GENERAL, context.getString(R.string.channel_general_name), default),
        )
        created = true
    }
}
