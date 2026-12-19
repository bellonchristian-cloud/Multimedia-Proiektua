package eus.christian.myapplication.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import eus.christian.myapplication.core.datastore.AppPreferences
import eus.christian.myapplication.core.util.AppClock
import eus.christian.myapplication.core.util.applyAppLanguage
import eus.christian.myapplication.data.backup.BackupImportMode
import eus.christian.myapplication.data.backup.BackupImportResult
import eus.christian.myapplication.data.backup.BackupPreview
import eus.christian.myapplication.data.backup.DataBackupManager
import eus.christian.myapplication.service.CheckinReminderScheduler
import eus.christian.myapplication.service.SessionReminderScheduler
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BackupOperation { EXPORTING, READING_IMPORT, IMPORTING }

data class DataBackupUiState(
    val busy: Boolean = false,
    val operation: BackupOperation? = null,
    val exportDone: Boolean = false,
    val exportError: String? = null,
    val pendingImport: BackupPreview? = null,
    val importResult: BackupImportResult? = null,
    val importError: String? = null,
)

@HiltViewModel
class DataBackupViewModel @Inject constructor(
    private val backupManager: DataBackupManager,
    private val preferences: AppPreferences,
    private val clock: AppClock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(DataBackupUiState())
    val state: StateFlow<DataBackupUiState> = _state.asStateFlow()

    private var pendingJson: String? = null

    fun suggestedFileName(): String = "pumpgrid-${clock.today()}.json"

    fun exportToUri(uri: Uri) {
        if (_state.value.busy) return
        _state.update {
            it.copy(
                busy = true,
                operation = BackupOperation.EXPORTING,
                exportDone = false,
                exportError = null,
                importResult = null,
                importError = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                val json = backupManager.exportJson()
                withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("No se pudo abrir el archivo de destino")
                    output.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(json) }
                }
            }.onSuccess {
                _state.update { it.copy(busy = false, operation = null, exportDone = true) }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        busy = false,
                        operation = null,
                        exportError = error.message ?: "Error desconocido",
                    )
                }
            }
        }
    }

    fun prepareImport(uri: Uri) {
        if (_state.value.busy) return
        _state.update {
            it.copy(
                busy = true,
                operation = BackupOperation.READING_IMPORT,
                exportDone = false,
                exportError = null,
                importResult = null,
                importError = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("No se pudo abrir el archivo seleccionado")
                    input.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
                }
                val preview = backupManager.preview(text)
                text to preview
            }.onSuccess { (text, preview) ->
                pendingJson = text
                _state.update {
                    it.copy(busy = false, operation = null, pendingImport = preview)
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        busy = false,
                        operation = null,
                        importError = error.message ?: "Error desconocido",
                    )
                }
            }
        }
    }

    fun confirmImport(mode: BackupImportMode) {
        val json = pendingJson ?: return
        if (_state.value.busy) return
        _state.update {
            it.copy(
                busy = true,
                operation = BackupOperation.IMPORTING,
                pendingImport = null,
                importResult = null,
                importError = null,
            )
        }
        viewModelScope.launch {
            runCatching {
                val result = backupManager.importJson(json, mode)
                syncAfterImport()
                result
            }.onSuccess { result ->
                pendingJson = null
                _state.update {
                    it.copy(busy = false, operation = null, importResult = result)
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        busy = false,
                        operation = null,
                        importError = error.message ?: "Error desconocido",
                    )
                }
            }
        }
    }

    fun cancelImport() {
        pendingJson = null
        _state.update { it.copy(pendingImport = null) }
    }

    private suspend fun syncAfterImport() {
        if (preferences.checkinReminderEnabled.first()) {
            CheckinReminderScheduler.schedule(context)
        } else {
            CheckinReminderScheduler.cancel(context)
        }
        if (preferences.sessionReminderEnabled.first()) {
            SessionReminderScheduler.schedule(context, preferences.sessionReminderHour.first())
        } else {
            SessionReminderScheduler.cancel(context)
        }
        applyAppLanguage(preferences.language.first())
    }
}
