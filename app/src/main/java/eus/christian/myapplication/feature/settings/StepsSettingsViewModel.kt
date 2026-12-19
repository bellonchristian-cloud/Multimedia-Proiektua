package eus.christian.myapplication.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.database.dao.StepsDao
import eus.christian.myapplication.core.database.entity.StepDayEntity
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.model.StepSource
import eus.christian.myapplication.health.HealthConnectManager
import eus.christian.myapplication.service.StepCounterService
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StepsSettingsUiState(
    val trackingEnabled: Boolean = false,
    val healthConnectAvailable: Boolean = false,
    val healthConnectGranted: Boolean = false,
    val permissionError: Boolean = false,
)

@HiltViewModel
class StepsSettingsViewModel @Inject constructor(
    private val preferences: AppPreferences,
    private val healthConnectManager: HealthConnectManager,
    private val stepsDao: StepsDao,
    private val clock: AppClock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(StepsSettingsUiState())
    val state: StateFlow<StepsSettingsUiState> = _state.asStateFlow()

    val healthPermissions: Set<String> get() = healthConnectManager.stepsPermissions

    init {
        viewModelScope.launch {
            preferences.stepsTrackingEnabled.collect { enabled ->
                _state.update { it.copy(trackingEnabled = enabled) }
            }
        }
        refreshStatus()
    }

    fun refreshStatus() {
        viewModelScope.launch {
            val available = runCatching { healthConnectManager.isAvailable() }.getOrDefault(false)
            val granted = if (available) {
                runCatching { healthConnectManager.hasStepsPermission() }.getOrDefault(false)
            } else {
                false
            }
            _state.update {
                it.copy(
                    healthConnectAvailable = available,
                    healthConnectGranted = granted,
                )
            }
            if (available && granted && preferences.stepsTrackingEnabled.first()) {
                syncHealthConnectSteps()
            }
        }
    }

    private suspend fun syncHealthConnectSteps() {
        val today = clock.today()
        val from = today.minusDays(29)
        val counts = healthConnectManager.readDailySteps(from, today) ?: return
        val now = clock.now()
        val existingByDate = stepsDao.getDaysBetween(from, today).associateBy { it.localDate }
        val updates = counts.mapNotNull { (date, steps) ->
            if (steps <= 0 || date.isBefore(from) || date.isAfter(today)) return@mapNotNull null
            val existing = existingByDate[date]
            if (existing != null && existing.source == StepSource.HEALTH_CONNECT && existing.steps == steps) {
                null
            } else {
                StepDayEntity(
                    localDate = date,
                    steps = steps,
                    source = StepSource.HEALTH_CONNECT,
                    updatedAt = now,
                )
            }
        }
        if (updates.isNotEmpty()) stepsDao.upsertDays(updates)
    }

    fun enableHealthConnectTracking() {
        viewModelScope.launch {
            preferences.setStepsTrackingEnabled(true)
            _state.update {
                it.copy(
                    trackingEnabled = true,
                    healthConnectGranted = true,
                    permissionError = false,
                )
            }
            StepCounterService.stop(context)
            syncHealthConnectSteps()
        }
    }

    fun enableSensorTracking() {
        viewModelScope.launch {
            preferences.setStepsTrackingEnabled(true)
            _state.update {
                it.copy(
                    trackingEnabled = true,
                    permissionError = false,
                )
            }
            StepCounterService.start(context)
        }
    }

    fun disableTracking() {
        viewModelScope.launch {
            preferences.setStepsTrackingEnabled(false)
            _state.update { it.copy(trackingEnabled = false) }
            StepCounterService.stop(context)
        }
    }

    fun onPermissionDenied() {
        _state.update { it.copy(permissionError = true) }
    }
}
