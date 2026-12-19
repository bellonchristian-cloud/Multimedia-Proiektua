package eus.christian.myapplication.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.service.CheckinReminderScheduler
import eus.christian.myapplication.service.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class App : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        appScope.launch {
            runCatching {
                if (AppPreferences(this@App).checkinReminderEnabled.first()) {
                    CheckinReminderScheduler.schedule(this@App)
                } else {
                    CheckinReminderScheduler.cancel(this@App)
                }
            }
        }
    }
}
