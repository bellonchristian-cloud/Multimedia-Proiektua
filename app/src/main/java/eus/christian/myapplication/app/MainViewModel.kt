package eus.christian.myapplication.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.CatalogSeedResult
import eus.christian.myapplication.core.database.CatalogSeeder
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.ThemeMode
import eus.christian.myapplication.service.CheckinReminderScheduler
import eus.christian.myapplication.service.SessionReminderScheduler
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    private val preferences: AppPreferences,
    private val catalogSeeder: CatalogSeeder,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ThemeMode.SYSTEM,
    )

    val language: StateFlow<AppLanguage> = preferences.language.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppLanguage.SYSTEM,
    )

    val soundEnabled: StateFlow<Boolean> = preferences.soundEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val hapticsEnabled: StateFlow<Boolean> = preferences.hapticsEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val defaultRestSec: StateFlow<Int> = preferences.defaultRestSec.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 120,
    )

    val defaultTargetRir: StateFlow<Int> = preferences.defaultTargetRir.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 2,
    )

    val restAutoStart: StateFlow<Boolean> = preferences.restAutoStart.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val checkinReminderEnabled: StateFlow<Boolean> = preferences.checkinReminderEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val workoutNotificationsEnabled: StateFlow<Boolean> = preferences.workoutNotificationsEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val sessionReminderEnabled: StateFlow<Boolean> = preferences.sessionReminderEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val sessionReminderHour: StateFlow<Int> = preferences.sessionReminderHour.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 18,
    )

    val onboardingDone: StateFlow<Boolean?> = preferences.onboardingDone
        .map<Boolean, Boolean?> { it }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val _catalogState = MutableStateFlow<CatalogSeedResult?>(null)
    val catalogState: StateFlow<CatalogSeedResult?> = _catalogState.asStateFlow()

    init {
        refreshCatalog()
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            val seeded = catalogSeeder.ensureSeeded()
            _catalogState.value = seeded
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferences.setLanguage(language) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setSoundEnabled(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setHapticsEnabled(enabled) }
    }

    fun setDefaultRestSec(seconds: Int) {
        viewModelScope.launch { preferences.setDefaultRestSec(seconds) }
    }

    fun setDefaultTargetRir(rir: Int) {
        viewModelScope.launch { preferences.setDefaultTargetRir(rir) }
    }

    fun setRestAutoStart(enabled: Boolean) {
        viewModelScope.launch { preferences.setRestAutoStart(enabled) }
    }

    fun setCheckinReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setCheckinReminderEnabled(enabled)
            if (enabled) CheckinReminderScheduler.schedule(context) else CheckinReminderScheduler.cancel(context)
        }
    }

    fun setWorkoutNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setWorkoutNotificationsEnabled(enabled) }
    }

    fun setSessionReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setSessionReminderEnabled(enabled)
            if (enabled) {
                SessionReminderScheduler.schedule(context, preferences.sessionReminderHour.first())
            } else {
                SessionReminderScheduler.cancel(context)
            }
        }
    }

    fun setSessionReminderHour(hour: Int) {
        viewModelScope.launch {
            val normalized = hour.coerceIn(0, 23)
            preferences.setSessionReminderHour(normalized)
            if (preferences.sessionReminderEnabled.first()) {
                SessionReminderScheduler.schedule(context, normalized)
            }
        }
    }
}
