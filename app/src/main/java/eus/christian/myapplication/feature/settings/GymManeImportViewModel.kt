package eus.christian.myapplication.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import eus.christian.myapplication.data.gymmane.GymManeImportSummary
import eus.christian.myapplication.data.gymmane.GymManeImporter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class GymManeImportUiState(
    val busy: Boolean = false,
    val summary: GymManeImportSummary? = null,
    val error: String? = null,
)

@HiltViewModel
class GymManeImportViewModel @Inject constructor(
    private val importer: GymManeImporter,
) : ViewModel() {
    private val _state = MutableStateFlow(GymManeImportUiState())
    val state: StateFlow<GymManeImportUiState> = _state.asStateFlow()

    fun importFromUri(uri: Uri) {
        if (_state.value.busy) return
        _state.value = GymManeImportUiState(busy = true)
        viewModelScope.launch {
            runCatching { importer.importFromUri(uri) }
                .onSuccess { summary -> _state.value = GymManeImportUiState(summary = summary) }
                .onFailure { error ->
                    _state.value = GymManeImportUiState(
                        error = error.message ?: "Error desconocido",
                    )
                }
        }
    }

    fun clearResult() {
        if (!_state.value.busy) _state.value = GymManeImportUiState()
    }
}
