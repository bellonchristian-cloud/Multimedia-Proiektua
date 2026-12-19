package eus.christian.myapplication.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors

/**
 * Diálogo reutilizable para ajustar el temporizador específico de un ejercicio.
 * El valor confirmado son los segundos efectivos (0 = sin temporizador); si coincide
 * con el descanso predeterminado, quien llama elimina la sobrescritura.
 */
@Composable
fun ExerciseTimerDialog(
    title: String,
    currentRestSec: Int,
    baseRestSec: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var restSec by remember(currentRestSec, baseRestSec) { mutableStateOf(currentRestSec.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.session_rest_specific_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { restSec = baseRestSec.toString() }) {
                        Text(stringResource(R.string.session_rest_default_option, baseRestSec))
                    }
                    listOf(60, 90).forEach { seconds ->
                        TextButton(onClick = { restSec = seconds.toString() }) { Text("$seconds s") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(120, 180).forEach { seconds ->
                        TextButton(onClick = { restSec = seconds.toString() }) { Text("$seconds s") }
                    }
                    TextButton(onClick = { restSec = "0" }) {
                        Text(stringResource(R.string.session_rest_no_timer))
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = restSec,
                    onValueChange = { restSec = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_rest_seconds)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(restSec.toIntOrNull()?.coerceIn(0, 1800) ?: currentRestSec)
                },
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
