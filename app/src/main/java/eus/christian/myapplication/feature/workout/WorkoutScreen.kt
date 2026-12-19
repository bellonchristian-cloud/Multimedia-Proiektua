package eus.christian.myapplication.feature.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.core.database.entity.SessionSetEntity
import eus.christian.myapplication.core.database.entity.SetLogEntity
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.SessionDetail
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.ConfirmDialog
import eus.christian.myapplication.feature.plans.cardioTypeLabel
import eus.christian.myapplication.feature.plans.intensityLabel
import java.util.Locale

@Composable
fun WorkoutScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showFinishConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showCardioDialog by remember { mutableStateOf(false) }

    if (state.loading) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = colors.accent)
        }
        return
    }

    val detail = state.detail
    if (detail == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            BackHeader(title = stringResource(R.string.workout_title), onBack = onBack)
            Spacer(Modifier.height(20.dp))
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SectionLabel(stringResource(R.string.workout_section))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.workout_no_session),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.workout_no_session_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    PillButton(
                        text = stringResource(R.string.common_back),
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(title = detail.session.sessionName, onBack = onBack)
        Spacer(Modifier.height(10.dp))

        if (state.restRemainingSec > 0 || state.restRunning) {
            RestTimerCard(
                remainingSec = state.restRemainingSec,
                onAdjust = viewModel::adjustRest,
                onSkip = viewModel::skipRest,
            )
            Spacer(Modifier.height(12.dp))
        }

        detail.exercises.forEach { item ->
            EmberCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                Column {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.session_rest_summary, item.exercise.restSec),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(44.dp))
                        Text(
                            text = stringResource(R.string.workout_col_weight),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1.1f),
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.workout_col_reps),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(0.9f),
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.workout_col_rir),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(0.8f),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.width(44.dp))
                    }
                    item.sets.forEach { setData ->
                        WorkoutSetRow(
                            set = setData.set,
                            log = setData.log,
                            onComplete = { weight, reps, rir ->
                                viewModel.completeSet(
                                    setId = setData.set.id,
                                    weightKg = weight,
                                    reps = reps,
                                    rir = rir,
                                    restSec = item.exercise.restSec,
                                )
                            },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { viewModel.addExtraSet(item.exercise.id) }) {
                        Text(stringResource(R.string.session_add_set))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(4.dp))
        SectionLabel(stringResource(R.string.session_cardio_section))
        Spacer(Modifier.height(8.dp))
        if (detail.cardioLogs.isNotEmpty()) {
            detail.cardioLogs.forEach { log ->
                CardioLogRow(log)
                Spacer(Modifier.height(8.dp))
            }
        }
        PillButton(
            text = stringResource(R.string.session_add_cardio),
            onClick = { showCardioDialog = true },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(18.dp))
        PillButton(
            text = stringResource(R.string.workout_finish),
            onClick = { showFinishConfirm = true },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = { showDiscardConfirm = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.workout_discard), color = colors.danger)
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showFinishConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.workout_finish_title),
            message = stringResource(R.string.workout_finish_message),
            confirmLabel = stringResource(R.string.workout_finish),
            onConfirm = {
                showFinishConfirm = false
                viewModel.finishSession(onDone)
            },
            onDismiss = { showFinishConfirm = false },
        )
    }
    if (showDiscardConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.workout_discard_title),
            message = stringResource(R.string.workout_discard_message),
            confirmLabel = stringResource(R.string.workout_discard),
            onConfirm = {
                showDiscardConfirm = false
                viewModel.discardSession(onDone)
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
    if (showCardioDialog) {
        CardioLogDialog(
            onDismiss = { showCardioDialog = false },
            onConfirm = { type, distance, duration, hr, intensity, notes ->
                viewModel.logCardio(type, distance, duration, hr, intensity, notes)
                showCardioDialog = false
            },
        )
    }
}

@Composable
private fun WorkoutSetRow(
    set: SessionSetEntity,
    log: SetLogEntity?,
    onComplete: (Double?, Int?, Int?) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var weight by remember(set.id) {
        mutableStateOf(log?.weightKg?.toString() ?: set.targetWeightKg?.toString().orEmpty())
    }
    var reps by remember(set.id) {
        mutableStateOf((log?.reps ?: set.repMin).toString())
    }
    var rir by remember(set.id) {
        mutableStateOf(if (log != null) log.rir?.toString().orEmpty() else set.targetRir?.toString().orEmpty())
    }
    val completed = log?.completed == true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(44.dp)) {
            Text(
                text = "#${set.setIndex + 1}",
                style = MaterialTheme.typography.labelLarge,
                color = if (set.isWarmup) colors.textTertiary else colors.textSecondary,
            )
            if (set.isPerSide) {
                Text(
                    text = "L/R",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent,
                )
            }
        }
        OutlinedTextField(
            value = weight,
            onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
            modifier = Modifier
                .weight(1.1f)
                .padding(horizontal = 2.dp),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
            value = reps,
            onValueChange = { reps = it.filter(Char::isDigit) },
            modifier = Modifier
                .weight(0.9f)
                .padding(horizontal = 2.dp),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        OutlinedTextField(
            value = rir,
            onValueChange = { rir = it.filter(Char::isDigit) },
            modifier = Modifier
                .weight(0.8f)
                .padding(horizontal = 2.dp),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Spacer(Modifier.width(4.dp))
        CircularIconButton(
            icon = if (completed) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = stringResource(R.string.workout_complete_set),
            onClick = {
                onComplete(
                    weight.replace(',', '.').toDoubleOrNull(),
                    reps.toIntOrNull(),
                    rir.toIntOrNull(),
                )
            },
            filled = completed,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
private fun RestTimerCard(
    remainingSec: Int,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SectionLabel(stringResource(R.string.workout_rest_title), color = colors.accent)
            Spacer(Modifier.height(6.dp))
            val minutes = remainingSec / 60
            val seconds = remainingSec % 60
            Text(
                text = String.format(Locale.ROOT, "%d:%02d", minutes, seconds),
                style = MaterialTheme.typography.displayMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onAdjust(-15) }) { Text("-15 s") }
                TextButton(onClick = onSkip) { Text(stringResource(R.string.workout_rest_skip)) }
                TextButton(onClick = { onAdjust(15) }) { Text("+15 s") }
            }
        }
    }
}

@Composable
private fun CardioLogRow(log: CardioLogEntity) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
        Column {
            SectionLabel(stringResource(cardioTypeLabel(log.type)))
            Spacer(Modifier.height(2.dp))
            val details = buildList {
                add("${log.durationSec / 60} min")
                log.distanceKm?.let { add("$it km") }
                log.avgHeartRateBpm?.let { add("$it lpm") }
                add(stringResource(intensityLabel(log.intensity)))
            }.joinToString(" · ")
            Text(text = details, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}
