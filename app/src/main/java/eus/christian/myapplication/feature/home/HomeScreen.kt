package eus.christian.myapplication.feature.home

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import eus.christian.myapplication.core.designsystem.components.FilterChip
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.ScheduledOccurrenceEntity
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.MetricCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.feature.progress.ProgressDashboard
import eus.christian.myapplication.feature.progress.ProgressViewModel
import eus.christian.myapplication.feature.workout.CardioLogDialog
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(
    onOpenLibrary: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenWorkout: () -> Unit,
    todayViewModel: TodayViewModel = hiltViewModel(),
    progressViewModel: ProgressViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val todayState by todayViewModel.state.collectAsStateWithLifecycle()
    var showSkipDialog by remember { mutableStateOf<ScheduledOccurrenceEntity?>(null) }
    var showCardioDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { todayViewModel.refresh() }

    val date = todayState.today.takeIf { !it.isEqual(LocalDate.MIN) } ?: LocalDate.now()
    val configuration = LocalConfiguration.current
    val locale = Locale.forLanguageTag(contentLanguage(configuration.locales[0].language))
    val datePattern = if (locale.language == "eu") "EEEE, MMMM d" else "EEEE, d 'de' MMMM"
    val dateLabel = date.format(DateTimeFormatter.ofPattern(datePattern, locale))
        .replaceFirstChar { it.uppercase(locale) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        SectionLabel(stringResource(R.string.home_today))
        Spacer(Modifier.height(6.dp))
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(18.dp))
        TodayCard(
            state = todayState,
            onOpenPlans = onOpenPlans,
            onOpenWorkout = onOpenWorkout,
            onStart = { occurrenceId ->
                todayViewModel.startSession(occurrenceId) { onOpenWorkout() }
            },
            onSkip = { showSkipDialog = it },
            onRepeatSession = { sessionId -> todayViewModel.repeatSession(sessionId) { onOpenWorkout() } },
            onReschedule = { occurrence ->
                val calendar = Calendar.getInstance()
                calendar.add(Calendar.DAY_OF_YEAR, 1)
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth ->
                        todayViewModel.rescheduleOccurrence(occurrence.id, LocalDate.of(year, month + 1, dayOfMonth))
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH),
                ).apply {
                    datePicker.minDate = calendar.timeInMillis - 1000L
                }.show()
            },
        )

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { showCardioDialog = true }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.home_cardio_log))
            }
            TextButton(onClick = onOpenLibrary, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.home_open_library))
            }
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel(stringResource(R.string.progress_title))
        Spacer(Modifier.height(10.dp))
        ProgressDashboard(progressViewModel, onOpenWorkout = onOpenWorkout)
        Spacer(Modifier.height(16.dp))
    }

    showSkipDialog?.let { occurrence ->
        SkipDialog(
            onDismiss = { showSkipDialog = null },
            onConfirm = { justified, reason, note ->
                todayViewModel.skipOccurrence(occurrence.id, justified, reason, note)
                showSkipDialog = null
            },
        )
    }
    if (showCardioDialog) {
        CardioLogDialog(
            onDismiss = { showCardioDialog = false },
            onConfirm = { type, distance, duration, hr, intensity, notes ->
                todayViewModel.logStandaloneCardio(type, distance, duration, hr, intensity, notes)
                showCardioDialog = false
            },
        )
    }
}

@Composable
private fun TodayCard(
    state: TodayUiState,
    onOpenPlans: () -> Unit,
    onOpenWorkout: () -> Unit,
    onStart: (String) -> Unit,
    onSkip: (ScheduledOccurrenceEntity) -> Unit,
    onRepeatSession: (String) -> Unit,
    onReschedule: (ScheduledOccurrenceEntity) -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            val plan = state.activePlan
            if (plan == null) {
                SectionLabel(stringResource(R.string.home_today_section))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_plan_none),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.home_plan_none_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(14.dp))
                PillButton(
                    text = stringResource(R.string.home_go_plans),
                    onClick = onOpenPlans,
                    modifier = Modifier.fillMaxWidth(),
                )
                return@Column
            }
            SectionLabel(plan.name)
            Spacer(Modifier.height(8.dp))
            if (state.activeSession != null) {
                Text(
                    text = stringResource(R.string.home_continue_title, state.activeSession.sessionName),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = stringResource(R.string.home_continue_workout),
                    onClick = onOpenWorkout,
                    modifier = Modifier.fillMaxWidth(),
                )
                return@Column
            }
            val occurrence = state.occurrences.firstOrNull { it.stepType != StepType.REST }
                ?: state.occurrences.firstOrNull()
            if (occurrence == null) {
                Text(
                    text = stringResource(R.string.home_no_occurrence),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textSecondary,
                )
                return@Column
            }
            val sessionName = state.sessionNames[occurrence.planSessionId]
            when (occurrence.status) {
                OccurrenceStatus.REST -> {
                    Text(
                        text = stringResource(R.string.home_today_rest),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                }
                OccurrenceStatus.COMPLETED -> {
                    val latestSession = state.completedSessions.lastOrNull()
                    Text(
                        text = state.sessionNames[occurrence.planSessionId] ?: latestSession?.sessionName
                        ?: stringResource(R.string.home_today_session),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_today_done_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.sage,
                    )
                    if (latestSession != null) {
                        Spacer(Modifier.height(12.dp))
                        PillButton(
                            text = stringResource(R.string.history_repeat_session),
                            onClick = { onRepeatSession(latestSession.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                OccurrenceStatus.SKIPPED_JUSTIFIED, OccurrenceStatus.SKIPPED_UNJUSTIFIED -> {
                    Text(
                        text = stringResource(R.string.home_today_skipped),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textSecondary,
                    )
                }
                else -> {
                    Text(
                        text = sessionName ?: stringResource(R.string.home_today_session),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (occurrence.status == OccurrenceStatus.PLANNED) {
                        PillButton(
                            text = stringResource(R.string.home_start_workout),
                            onClick = { onStart(occurrence.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onSkip(occurrence) }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.home_skip))
                            }
                            TextButton(onClick = { onReschedule(occurrence) }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.home_reschedule))
                            }
                        }
                    } else {
                        PillButton(
                            text = stringResource(R.string.home_continue_workout),
                            onClick = onOpenWorkout,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkipDialog(
    onDismiss: () -> Unit,
    onConfirm: (justified: Boolean, reason: SkipReason?, note: String?) -> Unit,
) {
    var justified by remember { mutableStateOf(true) }
    var reason by remember { mutableStateOf(SkipReason.LACK_OF_TIME) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skip_dialog_title)) },
        text = {
            Column {
                FilterChip(
                    selected = justified,
                    onClick = { justified = true },
                    label = { Text(stringResource(R.string.skip_justified)) },
                )
                FilterChip(
                    selected = !justified,
                    onClick = { justified = false },
                    label = { Text(stringResource(R.string.skip_unjustified)) },
                )
                if (justified) {
                    Spacer(Modifier.height(8.dp))
                    SectionLabel(stringResource(R.string.skip_reason_label))
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkipReason.entries.forEach { item ->
                            FilterChip(
                                selected = reason == item,
                                onClick = { reason = item },
                                label = { Text(stringResource(skipReasonLabel(item))) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.skip_note_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(justified, if (justified) reason else null, note)
            }) { Text(stringResource(R.string.common_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

private fun skipReasonLabel(reason: SkipReason): Int = when (reason) {
    SkipReason.ILLNESS -> R.string.skip_reason_illness
    SkipReason.FATIGUE -> R.string.skip_reason_fatigue
    SkipReason.WORK_TRAVEL -> R.string.skip_reason_work_travel
    SkipReason.LACK_OF_TIME -> R.string.skip_reason_lack_of_time
    SkipReason.MOTIVATION -> R.string.skip_reason_motivation
    SkipReason.OTHER -> R.string.skip_reason_other
}
