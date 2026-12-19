package eus.christian.myapplication.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ProfileDao
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.domain.engine.CycleEngine
import eus.christian.myapplication.domain.model.CycleSettings
import eus.christian.myapplication.domain.model.CycleState
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.health.HealthConnectManager
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CycleMessage {
    IMPORTED,
    NO_DATA,
    PERMISSION_DENIED,
    UNAVAILABLE,
    ERROR,
}

data class CycleSettingsUiState(
    val loading: Boolean = true,
    val isFemale: Boolean = false,
    val settings: CycleSettings = CycleSettings(),
    val cycleState: CycleState = CycleState(),
    val healthConnectAvailable: Boolean = false,
    val healthConnectGranted: Boolean = false,
    val syncing: Boolean = false,
    val message: CycleMessage? = null,
)

@HiltViewModel
class CycleSettingsViewModel @Inject constructor(
    private val preferences: AppPreferences,
    private val profileDao: ProfileDao,
    private val clock: AppClock,
    private val healthConnectManager: HealthConnectManager,
) : ViewModel() {
    private val _state = MutableStateFlow(CycleSettingsUiState())
    val state: StateFlow<CycleSettingsUiState> = _state.asStateFlow()

    val requiredPermissions: Set<String> get() = healthConnectManager.requiredPermissions

    init {
        viewModelScope.launch {
            profileDao.observeProfile().collect { profile ->
                val female = profile?.sex == Sex.FEMALE
                _state.update { it.copy(isFemale = female) }
                if (female) refreshHealthConnectStatus()
            }
        }
        viewModelScope.launch {
            preferences.cycleSettings.collect { settings ->
                _state.update {
                    it.copy(
                        loading = false,
                        settings = settings,
                        cycleState = CycleEngine.evaluate(settings, clock.today()),
                    )
                }
            }
        }
    }

    private fun save(transform: (CycleSettings) -> CycleSettings) {
        viewModelScope.launch {
            preferences.updateCycleSettings(transform(_state.value.settings))
        }
    }

    fun setEnabled(enabled: Boolean) = save { it.copy(enabled = enabled) }

    fun setPregnancy(pregnancy: Boolean) = save {
        it.copy(pregnancy = pregnancy, enabled = if (pregnancy) true else it.enabled)
    }

    fun setLastPeriod(date: LocalDate) = save { it.copy(lastPeriodStart = date, enabled = true) }

    fun setPregnancyStart(date: LocalDate) = save { it.copy(pregnancyStart = date) }

    fun adjustCycleLength(delta: Int) = save {
        it.copy(cycleLengthDays = (it.cycleLengthDays + delta).coerceIn(18, 60))
    }

    fun adjustPeriodLength(delta: Int) = save {
        it.copy(periodLengthDays = (it.periodLengthDays + delta).coerceIn(1, 15))
    }

    fun refreshHealthConnectStatus() {
        viewModelScope.launch {
            val available = healthConnectManager.isAvailable()
            val granted = if (available) healthConnectManager.hasReadPermission() else false
            _state.update {
                it.copy(
                    healthConnectAvailable = available,
                    healthConnectGranted = granted,
                )
            }
        }
    }

    fun onHealthConnectPermissionResult(granted: Set<String>) {
        val accepted = granted.containsAll(requiredPermissions)
        _state.update {
            it.copy(
                healthConnectGranted = accepted,
                message = if (accepted) it.message else CycleMessage.PERMISSION_DENIED,
            )
        }
        if (accepted) importFromHealthConnect()
    }

    fun importFromHealthConnect() {
        if (_state.value.syncing) return
        _state.update { it.copy(syncing = true, message = null) }
        viewModelScope.launch {
            val available = healthConnectManager.isAvailable()
            if (!available) {
                _state.update { it.copy(syncing = false, message = CycleMessage.UNAVAILABLE) }
                return@launch
            }
            val result = runCatching {
                healthConnectManager.readPeriodStarts(clock.now())
            }
            result.onSuccess { starts ->
                if (starts.isEmpty()) {
                    _state.update { it.copy(syncing = false, message = CycleMessage.NO_DATA) }
                } else {
                    val sorted = starts.sortedDescending()
                    val diffs = sorted.zipWithNext { newer, older ->
                        ChronoUnit.DAYS.between(older, newer).toInt()
                    }.filter { it in 18..60 }
                    val averageCycle = if (diffs.isNotEmpty()) {
                        diffs.average().roundToInt().coerceIn(18, 60)
                    } else {
                        _state.value.settings.cycleLengthDays
                    }
                    val current = _state.value.settings
                    preferences.updateCycleSettings(
                        current.copy(
                            enabled = true,
                            pregnancy = false,
                            lastPeriodStart = sorted.first(),
                            cycleLengthDays = averageCycle,
                        ),
                    )
                    _state.update { it.copy(syncing = false, message = CycleMessage.IMPORTED) }
                }
            }.onFailure {
                _state.update { it.copy(syncing = false, message = CycleMessage.ERROR) }
            }
        }
    }
}
