package eus.christian.myapplication.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import eus.christian.myapplication.MainActivity
import eus.christian.myapplication.R

/**
 * Fase 0: esqueleto del servicio en primer plano para sesión activa y temporizador de descanso.
 * La lógica de descanso/cronómetro y persistencia se implementa en Fase 1.
 */
class WorkoutTimerService : Service() {
    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val openApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, NotificationChannels.WORKOUT_TIMER)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(getString(R.string.channel_timer_name))
            .setContentText(getString(R.string.channel_timer_active))
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = 1002
        const val ACTION_STOP = "eus.christian.myapplication.action.STOP_TIMER"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, WorkoutTimerService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, WorkoutTimerService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
