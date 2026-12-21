package eus.christian.myapplication.feature.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.PlanCycleStepEntity
import eus.christian.myapplication.core.database.entity.PlanSessionEntity
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.SelectableSettingRow
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.ConfirmDialog
import eus.christian.myapplication.feature.common.MuscleStimulusCard
import eus.christian.myapplication.feature.common.ScrollableAlertDialog
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick

@Composable
fun PlanDetailScreen(
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    viewModel: PlanDetailViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val plan = state.plan
    var showAddSession by remember { mutableStateOf(false) }
    var showAddStep by remember { mutableStateOf(false) }
    var scheduleDayDialog by remember { mutableStateOf<Int?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var renameName by remember { mutableStateOf("") }
    var renameDescription by remember { mutableStateOf("") }
    var deleteSessionTarget by remember { mutableStateOf<PlanSessionEntity?>(null) }
    var showMuscleMap by remember(plan?.id) { mutableStateOf(true) }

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
    if (plan == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
        ) {
            BackHeader(title = stringResource(R.string.plans_title), onBack = onBack)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.plan_not_found), color = colors.textSecondary)
        }
        return
    }

    val configuration = LocalConfiguration.current
    val locale = Locale.forLanguageTag(contentLanguage(configuration.locales[0].language))
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(
            title = plan.name,
            onBack = onBack,
            trailing = {
                CircularIconButton(
                    icon = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.common_edit),
                    onClick = {
                        renameName = plan.name
                        renameDescription = plan.description.orEmpty()
                        renameDialog = true
                    },
                )
            },
        )
        Spacer(Modifier.height(14.dp))

        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        SectionLabel(
                            stringResource(
                                if (plan.scheduleType == ScheduleType.FIXED_WEEKDAYS) R.string.plan_type_fixed else R.string.plan_type_cyclic,
                            ),
                        )
                        if (plan.isActive) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.plans_active_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.sage,
                            )
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.plan_activate_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    if (!plan.isActive) {
                        PillButton(
                            text = stringResource(R.string.plans_activate),
                            onClick = { viewModel.activate() },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { showDeleteConfirm = true }) {
                    Text(stringResource(R.string.common_delete), color = colors.danger)
                }
            }
        }

        if (state.sessions.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .feedbackClick { showMuscleMap = !showMuscleMap }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionLabel(stringResource(R.string.muscle_stimulus_plan_title))
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.muscle_stimulus_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            imageVector = if (showMuscleMap) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(
                                if (showMuscleMap) R.string.hide_muscle_map else R.string.show_muscle_map,
                            ),
                            tint = colors.textSecondary,
                        )
                    }
                    if (showMuscleMap) {
                        Spacer(Modifier.height(8.dp))
                        MuscleStimulusCard(
                            values = state.muscleStimulus,
                            gender = state.gender,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        if (plan.scheduleType == ScheduleType.FIXED_WEEKDAYS) {
            SectionLabel(stringResource(R.string.plan_schedule_section))
            Spacer(Modifier.height(8.dp))
            EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                Column {
                    (1..7).forEach { dayNumber ->
                        val day = DayOfWeek.of(dayNumber)
                        val assignment = state.schedule[dayNumber]
                        val session = state.sessions.firstOrNull { it.id == assignment?.planSessionId }
                        val stepLabel = when {
                            assignment == null || assignment.stepType == StepType.REST -> stringResource(R.string.plan_rest_label)
                            else -> session?.name ?: stringResource(R.string.plan_rest_label)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .feedbackClick { scheduleDayDialog = dayNumber }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = day.getDisplayName(TextStyle.FULL, locale)
                                    .replaceFirstChar { it.uppercase(locale) },
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = stepLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (assignment?.stepType == StepType.REST || assignment == null) colors.textSecondary else colors.accent,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        } else {
            SectionLabel(stringResource(R.string.plan_cycle_section))
            Spacer(Modifier.height(8.dp))
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    val nextStepIndex = state.cycleState?.nextStepIndex ?: 0
                    val nextStep = state.cycleSteps.getOrNull(nextStepIndex)
                    if (nextStep != null) {
                        val nextName = if (nextStep.stepType == StepType.REST) {
                            nextStep.label ?: stringResource(R.string.plan_rest_label)
                        } else {
                            state.sessions.firstOrNull { it.id == nextStep.planSessionId }?.name ?: "-"
                        }
                        Text(
                            text = stringResource(R.string.plan_cycle_next, nextName),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    if (state.cycleSteps.isEmpty()) {
                        Text(
                            text = stringResource(R.string.plan_cycle_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    } else {
                        state.cycleSteps.forEachIndexed { index, step ->
                            CycleStepRow(
                                index = index,
                                step = step,
                                sessionName = state.sessions.firstOrNull { it.id == step.planSessionId }?.name,
                                onRemove = { viewModel.removeCycleStep(step.id) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PillButton(
                        text = stringResource(R.string.plan_add_step),
                        onClick = { showAddStep = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        SectionLabel(stringResource(R.string.plan_sessions_section))
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.sessions.isEmpty()) {
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.plan_sessions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            } else {
                state.sessions.forEach { session ->
                    EmberCard(
                        modifier = Modifier.fillMaxWidth(),
                        padding = 14.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .feedbackClick { onOpenSession(session.id) },
                            ) {
                                SectionLabel(stringResource(sessionTypeLabel(session.type)))
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = session.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            CircularIconButton(
                                icon = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.common_delete),
                                onClick = { deleteSessionTarget = session },
                            )
                        }
                    }
                }
            }
            PillButton(
                text = stringResource(R.string.plan_new_session),
                onClick = { showAddSession = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showAddSession) {
        AddSessionDialog(
            onDismiss = { showAddSession = false },
            onCreate = { name, type ->
                viewModel.addSession(name, type)
                showAddSession = false
            },
        )
    }
    if (showAddStep) {
        ChooseStepDialog(
            title = stringResource(R.string.plan_add_step),
            sessions = state.sessions,
            includeRest = true,
            onDismiss = { showAddStep = false },
            onPickRest = {
                viewModel.addCycleStep(StepType.REST, null, null)
                showAddStep = false
            },
            onPickSession = { session ->
                viewModel.addCycleStep(
                    if (session.type == SessionType.CARDIO) StepType.CARDIO else StepType.WORKOUT,
                    session.id,
                    null,
                )
                showAddStep = false
            },
        )
    }
    scheduleDayDialog?.let { dayNumber ->
        ChooseStepDialog(
            title = stringResource(R.string.plan_day_dialog_title, DayOfWeek.of(dayNumber).getDisplayName(TextStyle.FULL, locale)),
            sessions = state.sessions,
            includeRest = true,
            onDismiss = { scheduleDayDialog = null },
            onPickRest = {
                viewModel.setScheduleDay(dayNumber, StepType.REST, null)
                scheduleDayDialog = null
            },
            onPickSession = { session ->
                viewModel.setScheduleDay(
                    dayNumber,
                    if (session.type == SessionType.CARDIO) StepType.CARDIO else StepType.WORKOUT,
                    session.id,
                )
                scheduleDayDialog = null
            },
        )
    }
    deleteSessionTarget?.let { session ->
        ConfirmDialog(
            title = stringResource(R.string.session_delete_title),
            message = stringResource(R.string.session_delete_message, session.name),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.deleteSession(session.id) },
            onDismiss = { deleteSessionTarget = null },
        )
    }
    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.plan_delete_title),
            message = stringResource(R.string.plan_delete_message, plan.name),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.deletePlan { onBack() } },
            onDismiss = { showDeleteConfirm = false },
        )
    }
    if (renameDialog) {
        ScrollableAlertDialog(
            title = stringResource(R.string.plan_edit_title),
            onDismiss = { renameDialog = false },
            onConfirm = {
                viewModel.updatePlanName(renameName, renameDescription)
                renameDialog = false
            },
        ) {
            OutlinedTextField(
                value = renameName,
                onValueChange = { renameName = it },
                label = { Text(stringResource(R.string.plan_name_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = renameDescription,
                onValueChange = { renameDescription = it },
                label = { Text(stringResource(R.string.plan_desc_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CycleStepRow(
    index: Int,
    step: PlanCycleStepEntity,
    sessionName: String?,
    onRemove: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}.",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textTertiary,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = if (step.stepType == StepType.REST) step.label ?: stringResource(R.string.plan_rest_label) else sessionName ?: "-",
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(R.string.common_delete),
            tint = colors.textSecondary,
            modifier = Modifier
                .size(22.dp)
                .feedbackClick(onClick = onRemove),
        )
    }
}

@Composable
private fun ChooseStepDialog(
    title: String,
    sessions: List<PlanSessionEntity>,
    includeRest: Boolean,
    onDismiss: () -> Unit,
    onPickRest: () -> Unit,
    onPickSession: (PlanSessionEntity) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                if (includeRest) {
                    TextButton(onClick = onPickRest, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.plan_rest_label))
                    }
                }
                sessions.forEach { session ->
                    TextButton(onClick = { onPickSession(session) }, modifier = Modifier.fillMaxWidth()) {
                        Text(session.name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun AddSessionDialog(
    onDismiss: () -> Unit,
    onCreate: (String, SessionType) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(SessionType.STRENGTH) }
    ScrollableAlertDialog(
        title = stringResource(R.string.plan_new_session),
        onDismiss = onDismiss,
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onCreate(name, type) },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.session_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        SessionType.entries.forEach { item ->
            SelectableSettingRow(
                title = stringResource(sessionTypeLabel(item)),
                selected = type == item,
                onClick = { type = item },
            )
        }
    }
}

fun sessionTypeLabel(type: SessionType): Int = when (type) {
    SessionType.STRENGTH -> R.string.session_type_strength
    SessionType.CARDIO -> R.string.session_type_cardio
    SessionType.MIXED -> R.string.session_type_mixed
}
