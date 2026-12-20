package eus.christian.myapplication.app

import android.app.ActivityManager
import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.service.CheckinReminderScheduler
import eus.christian.myapplication.service.NotificationChannels
import eus.christian.myapplication.service.SessionReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class App : Application(), SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val lowRam = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, if (lowRam) 0.15 else 0.25)
                    .build()
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        appScope.launch {
            runCatching {
                val preferences = AppPreferences(this@App)
                if (preferences.checkinReminderEnabled.first()) {
                    CheckinReminderScheduler.schedule(this@App)
                } else {
                    CheckinReminderScheduler.cancel(this@App)
                }
                val sessionEnabled = preferences.sessionReminderEnabled.first()
                val sessionHour = preferences.sessionReminderHour.first()
                if (sessionEnabled) {
                    SessionReminderScheduler.schedule(this@App, sessionHour)
                } else {
                    SessionReminderScheduler.cancel(this@App)
                }
            }
        }
    }
}
