package eus.christian.myapplication.feature.settings

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.ToggleSettingRow
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.CyclePhase
import eus.christian.myapplication.domain.model.CycleState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CycleSettingsCard(viewModel: CycleSettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (!state.isFemale) return
    val colors = LocalExtendedColors.current
    val permissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        viewModel.onHealthConnectPermissionResult(granted)
    }
    val requiredPermissions = remember { viewModel.requiredPermissions }

    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.settings_cycle_intro),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            ToggleSettingRow(
                title = stringResource(R.string.cycle_enable),
                subtitle = null,
                checked = state.settings.enabled,
                onCheckedChange = viewModel::setEnabled,
            )
            if (state.settings.enabled) {
                if (!state.settings.pregnancy) {
                    CycleDateRow(
                        label = stringResource(R.string.cycle_last_period),
                        date = state.settings.lastPeriodStart,
                        onPick = viewModel::setLastPeriod,
                    )
                    CycleStepperRow(
                        label = stringResource(R.string.cycle_length),
                        value = state.settings.cycleLengthDays,
                        onDecrease = { viewModel.adjustCycleLength(-1) },
                        onIncrease = { viewModel.adjustCycleLength(1) },
                    )
                    CycleStepperRow(
                        label = stringResource(R.string.cycle_period_length),
                        value = state.settings.periodLengthDays,
                        onDecrease = { viewModel.adjustPeriodLength(-1) },
                        onIncrease = { viewModel.adjustPeriodLength(1) },
                    )
                }
                ToggleSettingRow(
                    title = stringResource(R.string.cycle_pregnancy),
                    subtitle = null,
                    checked = state.settings.pregnancy,
                    onCheckedChange = viewModel::setPregnancy,
                )
                if (state.settings.pregnancy) {
                    CycleDateRow(
                        label = stringResource(R.string.cycle_pregnancy_start),
                        date = state.settings.pregnancyStart ?: state.settings.lastPeriodStart,
                        onPick = viewModel::setPregnancyStart,
                    )
                }
                if (state.cycleState.active) {
                    CycleSummary(state.cycleState)
                }
                Spacer(Modifier.height(4.dp))
                if (state.healthConnectAvailable) {
                    PillButton(
                        text = stringResource(
                            if (state.healthConnectGranted) {
                                R.string.cycle_health_connect_import
                            } else {
                                R.string.cycle_health_connect
                            },
                        ),
                        onClick = {
                            if (state.healthConnectGranted) {
                                viewModel.importFromHealthConnect()
                            } else {
                                permissionLauncher.launch(requiredPermissions)
                            }
                        },
                        enabled = !state.syncing,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.cycle_health_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                state.message?.let { message ->
                    Text(
                        text = stringResource(cycleMessageLabel(message)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message == CycleMessage.PERMISSION_DENIED || message == CycleMessage.ERROR) {
                            colors.danger
                        } else {
                            colors.textSecondary
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CycleSummary(cycle: CycleState) {
    val colors = LocalExtendedColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(
            text = stringResource(R.string.cycle_phase_label) + ": " + stringResource(cyclePhaseLabel(cycle.phase)),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        val detail = when {
            cycle.pregnancyWeek != null -> stringResource(R.string.cycle_status_pregnancy, cycle.pregnancyWeek)
            cycle.cycleDay != null -> stringResource(
                R.string.cycle_status_day,
                cycle.cycleDay,
                cycle.daysUntilPeriod ?: 0,
            )
            else -> ""
        }
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Text(
            text = stringResource(R.string.cycle_status_adjustment),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun CycleDateRow(
    label: String,
    date: LocalDate?,
    onPick: (LocalDate) -> Unit,
) {
    val colors = LocalExtendedColors.current
    val context = LocalContext.current
    val formatter = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()) }
    val initial = date ?: LocalDate.now()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        TextButton(
            onClick = {
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        onPick(LocalDate.of(year, month + 1, day))
                    },
                    initial.year,
                    initial.monthValue - 1,
                    initial.dayOfMonth,
                ).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                    show()
                }
            },
        ) {
            Text(date?.format(formatter) ?: stringResource(R.string.cycle_pick_date))
        }
    }
}

@Composable
private fun CycleStepperRow(
    label: String,
    value: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDecrease) { Text("−") }
            Text(
                text = stringResource(R.string.cycle_days, value),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
            TextButton(onClick = onIncrease) { Text("+") }
        }
    }
}

private fun cyclePhaseLabel(phase: CyclePhase?): Int = when (phase) {
    CyclePhase.MENSTRUAL -> R.string.cycle_phase_menstrual
    CyclePhase.FOLLICULAR -> R.string.cycle_phase_follicular
    CyclePhase.OVULATION -> R.string.cycle_phase_ovulation
    CyclePhase.LUTEAL -> R.string.cycle_phase_luteal
    CyclePhase.PREGNANCY_FIRST -> R.string.cycle_phase_pregnancy_first
    CyclePhase.PREGNANCY_SECOND -> R.string.cycle_phase_pregnancy_second
    CyclePhase.PREGNANCY_THIRD -> R.string.cycle_phase_pregnancy_third
    null -> R.string.cycle_phase_unknown
}

private fun cycleMessageLabel(message: CycleMessage): Int = when (message) {
    CycleMessage.IMPORTED -> R.string.cycle_health_imported
    CycleMessage.NO_DATA -> R.string.cycle_health_no_data
    CycleMessage.PERMISSION_DENIED -> R.string.cycle_health_permission_denied
    CycleMessage.UNAVAILABLE -> R.string.cycle_health_unavailable
    CycleMessage.ERROR -> R.string.cycle_health_error
}
