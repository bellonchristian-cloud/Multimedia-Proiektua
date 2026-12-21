package eus.christian.myapplication.feature.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors

/**
 * Diálogo reutilizable para ajustar el RIR específico de un ejercicio.
 * El valor confirmado es el RIR efectivo (0-10); si coincide con el predeterminado,
 * quien llama elimina la sobrescritura.
 */
@Composable
fun ExerciseRirDialog(
    title: String,
    currentRir: Int,
    defaultRir: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var rir by remember(currentRir, defaultRir) { mutableStateOf(currentRir.coerceIn(0, 10)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.exercise_rir_specific_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { rir = (rir - 1).coerceAtLeast(0) }) {
                        Text("−")
                    }
                    Text(
                        text = if (rir == 0) {
                            stringResource(R.string.workout_rir_failure)
                        } else {
                            rir.toString()
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { rir = (rir + 1).coerceAtMost(10) }) {
                        Text("+")
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { rir = defaultRir.coerceIn(0, 10) }) {
                    Text(stringResource(R.string.exercise_rir_default_option, defaultRir))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(rir) }) {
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
