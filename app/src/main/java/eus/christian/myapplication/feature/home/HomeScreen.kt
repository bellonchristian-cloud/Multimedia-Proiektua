package eus.christian.myapplication.feature.home

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import eus.christian.myapplication.core.designsystem.components.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import eus.christian.myapplication.core.designsystem.components.SelectionDropdown
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.engine.CalendarDayMark
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.feature.progress.ConsistencyCard
import eus.christian.myapplication.feature.progress.HistoryDayHost
import eus.christian.myapplication.feature.progress.ProgressViewModel
import eus.christian.myapplication.feature.progress.StepsSection
import eus.christian.myapplication.feature.workout.CardioLogDialog
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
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
    val progressState by progressViewModel.state.collectAsStateWithLifecycle()
    var showSkipDialog by remember { mutableStateOf<ScheduledOccurrenceEntity?>(null) }
    var showCardioDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        progressViewModel.refreshOverview()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        todayViewModel.refresh()
        if (!progressViewModel.state.value.loading) {
            progressViewModel.refreshOverview()
        }
    }

    val date = todayState.today.takeIf { !it.isEqual(LocalDate.MIN) } ?: LocalDate.now()
    val configuration = LocalConfiguration.current
    val locale = Locale.forLanguageTag(contentLanguage(configuration.locales[0].language))
    val datePattern = when (locale.language) {
        "eu", "en" -> "EEEE, MMMM d"
        else -> "EEEE, d 'de' MMMM"
    }
    val dateLabel = remember(date, locale, datePattern) {
        date.format(DateTimeFormatter.ofPattern(datePattern, locale))
            .replaceFirstChar { it.uppercase(locale) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel(stringResource(R.string.home_today))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.size(12.dp))
            StreakPill(streak = progressState.streak)
        }

        Spacer(Modifier.height(18.dp))
        val selectedPlan = todayState.activePlan ?: todayState.availablePlans.firstOrNull()
        if (selectedPlan != null && todayState.availablePlans.isNotEmpty()) {
            EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                Column {
                    SectionLabel(stringResource(R.string.home_plan_switch_label))
                    Spacer(Modifier.height(4.dp))
                    SelectionDropdown(
                        selected = selectedPlan,
                        options = todayState.availablePlans,
                        onSelect = { plan -> todayViewModel.setActivePlan(plan.id) },
                        optionLabel = { plan ->
                            if (plan.isActive) "✓ ${plan.name}" else plan.name
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        TodayCard(
            state = todayState,
            onOpenPlans = onOpenPlans,
            onOpenWorkout = onOpenWorkout,
            onOpenDay = { progressViewModel.openHistoryDay(date) },
            onStart = { occurrenceId ->
                todayViewModel.startSession(occurrenceId) { onOpenWorkout() }
            },
            onSkip = { showSkipDialog = it },
            onSkipRest = { todayViewModel.skipToNextSession(it.id) },
            onUnjustify = { todayViewModel.unjustifyOccurrence(it.id) },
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
        HomeWeekStrip(
            state = todayState,
            locale = locale,
            onDayClick = { day -> progressViewModel.openHistoryDay(day) },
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

        Spacer(Modifier.height(16.dp))
        StepsSection(
            state = progressState,
            viewModel = progressViewModel,
        )
        Spacer(Modifier.height(16.dp))
        ConsistencyCard(
            state = progressState,
            locale = locale,
            onDayClick = progressViewModel::openHistoryDay,
            onShiftMonth = progressViewModel::shiftCalendarMonth,
            onSelectMonth = progressViewModel::selectCalendarMonth,
        )
        Spacer(Modifier.height(16.dp))
    }

    showSkipDialog?.let { occurrence ->
        SkipDialog(
            isCyclicPlan = todayState.activePlan?.scheduleType == ScheduleType.CYCLIC_ROTATION,
            onSkipToNextSession = {
                todayViewModel.skipToNextSession(occurrence.id)
                showSkipDialog = null
            },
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
    HistoryDayHost(
        state = progressState,
        locale = locale,
        viewModel = progressViewModel,
        onOpenWorkout = onOpenWorkout,
    )
}

@Composable
private fun TodayCard(
    state: TodayUiState,
    onOpenPlans: () -> Unit,
    onOpenWorkout: () -> Unit,
    onOpenDay: () -> Unit,
    onStart: (String) -> Unit,
    onSkip: (ScheduledOccurrenceEntity) -> Unit,
    onSkipRest: (ScheduledOccurrenceEntity) -> Unit,
    onUnjustify: (ScheduledOccurrenceEntity) -> Unit,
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
                SessionMeta(state, state.activeSession.planSessionId)
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = stringResource(R.string.home_continue_workout),
                    onClick = onOpenWorkout,
                    sound = UiSound.START,
                    modifier = Modifier.fillMaxWidth(),
                )
                return@Column
            }
            val occurrence = state.occurrences.firstOrNull {
                it.status == OccurrenceStatus.IN_PROGRESS || it.status == OccurrenceStatus.PLANNED
            } ?: state.occurrences.firstOrNull {
                it.stepType == StepType.REST && it.status == OccurrenceStatus.REST
            } ?: state.occurrences.firstOrNull {
                it.status != OccurrenceStatus.RESCHEDULED
            } ?: state.occurrences.firstOrNull()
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
                    if (plan.scheduleType == ScheduleType.CYCLIC_ROTATION) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { onSkipRest(occurrence) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.home_skip_rest_day))
                        }
                    }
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
                    SessionMeta(state, occurrence.planSessionId)
                    if (latestSession != null) {
                        Spacer(Modifier.height(12.dp))
                        PillButton(
                            text = stringResource(R.string.history_repeat_session),
                            onClick = { onRepeatSession(latestSession.id) },
                            sound = UiSound.START,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onOpenDay, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.home_view_day))
                    }
                }
                OccurrenceStatus.SKIPPED_JUSTIFIED, OccurrenceStatus.SKIPPED_UNJUSTIFIED -> {
                    Text(
                        text = stringResource(R.string.home_today_skipped),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textSecondary,
                    )
                    if (occurrence.status == OccurrenceStatus.SKIPPED_JUSTIFIED) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { onUnjustify(occurrence) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.home_unjustify))
                        }
                    }
                }
                else -> {
                    Text(
                        text = sessionName ?: stringResource(R.string.home_today_session),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    SessionMeta(state, occurrence.planSessionId)
                    Spacer(Modifier.height(12.dp))
                    if (occurrence.status == OccurrenceStatus.PLANNED) {
                        PillButton(
                            text = stringResource(R.string.home_start_workout),
                            onClick = { onStart(occurrence.id) },
                            sound = UiSound.START,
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
                            sound = UiSound.START,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakPill(streak: Int) {
    val colors = LocalExtendedColors.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.bgRaised)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = streak.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = colors.accent,
        )
        Text(
            text = stringResource(R.string.progress_streak).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun SessionMeta(state: TodayUiState, planSessionId: String?) {
    val exercises = planSessionId?.let { state.sessionExerciseCounts[it] } ?: 0
    val sets = planSessionId?.let { state.sessionSetCounts[it] } ?: 0
    if (exercises <= 0) return
    val colors = LocalExtendedColors.current
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.home_session_summary, exercises, sets),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
}

@Composable
private fun HomeWeekStrip(
    state: TodayUiState,
    locale: Locale,
    onDayClick: (LocalDate) -> Unit,
) {
    if (state.weekDays.isEmpty()) return
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
        Column {
            SectionLabel(stringResource(R.string.home_week_title))
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                state.weekDays.forEach { day ->
                    val label = day.date.dayOfWeek
                        .getDisplayName(TextStyle.NARROW, locale)
                        .uppercase(locale)
                    val bg = when (day.mark) {
                        CalendarDayMark.COMPLETED -> colors.sage
                        CalendarDayMark.JUSTIFIED -> colors.warn
                        CalendarDayMark.UNJUSTIFIED -> colors.danger
                        CalendarDayMark.REST -> colors.mutedFill
                        CalendarDayMark.PLANNED -> colors.bgRaised2
                        CalendarDayMark.NONE -> Color.Transparent
                    }
                    val fg = when {
                        day.isFuture && day.mark == CalendarDayMark.NONE -> colors.textTertiary.copy(alpha = 0.5f)
                        day.mark == CalendarDayMark.COMPLETED ||
                            day.mark == CalendarDayMark.JUSTIFIED ||
                            day.mark == CalendarDayMark.UNJUSTIFIED -> colors.onEmber
                        day.mark == CalendarDayMark.REST -> colors.textTertiary
                        day.isToday -> colors.textPrimary
                        else -> colors.textSecondary
                    }
                    val borderColor = if (day.isToday && day.mark != CalendarDayMark.COMPLETED) {
                        colors.accent
                    } else {
                        null
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .feedbackClick(enabled = !day.isFuture, sound = UiSound.SELECTION) { onDayClick(day.date) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (day.isToday) colors.textPrimary else colors.textTertiary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .then(
                                    if (borderColor != null) {
                                        Modifier.border(1.5.dp, borderColor, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = day.date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = fg,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkipDialog(
    isCyclicPlan: Boolean,
    onSkipToNextSession: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (justified: Boolean, reason: SkipReason?, note: String?) -> Unit,
) {
    var skipWholeDay by remember { mutableStateOf(!isCyclicPlan) }
    var justified by remember { mutableStateOf(true) }
    var reason by remember { mutableStateOf(SkipReason.LACK_OF_TIME) }
    var note by remember { mutableStateOf("") }
    val skipNextSession = isCyclicPlan && !skipWholeDay
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (isCyclicPlan) R.string.skip_session_dialog_title else R.string.skip_dialog_title,
                ),
            )
        },
        text = {
            Column {
                if (isCyclicPlan) {
                    FilterChip(
                        selected = !skipWholeDay,
                        onClick = { skipWholeDay = false },
                        label = { Text(stringResource(R.string.skip_to_next_session)) },
                    )
                    FilterChip(
                        selected = skipWholeDay,
                        onClick = { skipWholeDay = true },
                        label = { Text(stringResource(R.string.skip_whole_day)) },
                    )
                }
                if (skipNextSession) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.skip_to_next_session_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalExtendedColors.current.textSecondary,
                    )
                } else {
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
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (skipNextSession) {
                    onSkipToNextSession()
                } else {
                    onConfirm(justified, if (justified) reason else null, note)
                }
            }) {
                Text(
                    stringResource(
                        if (skipNextSession) R.string.skip_next_session_action else R.string.common_confirm,
                    ),
                )
            }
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
