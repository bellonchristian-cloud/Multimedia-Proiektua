package eus.christian.myapplication.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.core.database.dao.ExerciseDao
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class ExerciseTimerOverrideUi(
    val exerciseId: String,
    val name: String,
    val restSec: Int,
)

data class TimerSettingsUiState(
    val defaultRestSec: Int = 120,
    val overrides: List<ExerciseTimerOverrideUi> = emptyList(),
)

@HiltViewModel
class TimerSettingsViewModel @Inject constructor(
    private val preferences: AppPreferences,
    private val exerciseDao: ExerciseDao,
) : ViewModel() {
    private val _state = MutableStateFlow(TimerSettingsUiState())
    val state: StateFlow<TimerSettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(preferences.exerciseRestOverrides, preferences.defaultRestSec) { overrides, base ->
                overrides.filterValues { it != base } to base
            }.collectLatest { (overrides, base) ->
                val exerciseNames = if (overrides.isEmpty()) {
                    emptyMap()
                } else {
                    runCatching {
                        exerciseDao.getByIds(overrides.keys.toList()).associate { item ->
                            item.id to ExerciseNameFormatter.withoutVariant(item.nameOriginal)
                        }
                    }.getOrDefault(emptyMap())
                }
                val items = overrides
                    .map { (id, seconds) ->
                        ExerciseTimerOverrideUi(
                            exerciseId = id,
                            name = exerciseNames[id] ?: id,
                            restSec = seconds,
                        )
                    }
                    .sortedBy { it.name.lowercase() }
                _state.value = TimerSettingsUiState(defaultRestSec = base, overrides = items)
            }
        }
    }

    fun setExerciseRest(exerciseId: String, seconds: Int) {
        viewModelScope.launch {
            preferences.setExerciseRestOverride(exerciseId, seconds)
        }
    }
}
