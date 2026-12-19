package eus.christian.myapplication.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import eus.christian.myapplication.MainActivity
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.entity.StepDayEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.domain.engine.StepBucketTracker
import eus.christian.myapplication.domain.engine.StepTrackerState
import eus.christian.myapplication.domain.model.StepSource
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@AndroidEntryPoint
class StepCounterService : Service(), SensorEventListener {
    @Inject lateinit var stepsDao: StepsDao
    @Inject lateinit var preferences: AppPreferences

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sensorManager: SensorManager? = null
    private var stepSensor: Sensor? = null
    private var trackerState: StepTrackerState? = null
    private var listenerRegistered = false
    private var lastPersistMs = 0L

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        sensorManager = getSystemService(SensorManager::class.java)
        stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }
        startForegroundNotification()
        val sensor = stepSensor
        if (sensor == null) {
            stopTracking()
            return START_NOT_STICKY
        }
        scope.launch {
            if (trackerState == null) {
                preferences.readStepTrackerState()?.let { (day, raw, steps) ->
                    trackerState = StepTrackerState(day, raw, steps)
                }
            }
            if (!listenerRegistered) {
                sensorManager?.registerListener(this@StepCounterService, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                listenerRegistered = true
            }
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, NotificationChannels.STEPS)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(getString(R.string.channel_steps_name))
            .setContentText(getString(R.string.channel_steps_active))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setSilent(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_STEP_COUNTER) return
        val raw = event.values.firstOrNull()?.toLong() ?: return
        val today = LocalDate.now()
        val previous = trackerState
        val update = StepBucketTracker.update(previous, raw, today)
        trackerState = update.state
        val nowMs = System.currentTimeMillis()

        if (update.previousDay != null && update.previousSteps != null) {
            val previousDay = update.previousDay
            val previousSteps = update.previousSteps
            scope.launch {
                stepsDao.upsertDay(
                    StepDayEntity(
                        localDate = previousDay,
                        steps = previousSteps,
                        source = StepSource.SENSOR,
                        updatedAt = Instant.ofEpochMilli(nowMs),
                    ),
                )
            }
        }
        val shouldPersist = update.previousDay != null || (update.stepsChanged && nowMs - lastPersistMs >= 1000L)
        if (shouldPersist) {
            lastPersistMs = nowMs
            val state = update.state
            scope.launch {
                stepsDao.upsertDay(
                    StepDayEntity(
                        localDate = state.day,
                        steps = state.stepsToday,
                        source = StepSource.SENSOR,
                        updatedAt = Instant.ofEpochMilli(nowMs),
                    ),
                )
                preferences.saveStepTrackerState(state.day, state.lastRaw, state.stepsToday)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun stopTracking() {
        if (listenerRegistered) {
            sensorManager?.unregisterListener(this)
            listenerRegistered = false
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (listenerRegistered) {
            sensorManager?.unregisterListener(this)
            listenerRegistered = false
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "eus.christian.myapplication.action.STOP_STEPS"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, StepCounterService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, StepCounterService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
