package eus.christian.myapplication.feature.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.PlanEntity
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.SelectableSettingRow
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.feature.common.ConfirmDialog
import eus.christian.myapplication.feature.common.ScrollableAlertDialog
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick

@Composable
fun PlansScreen(
    onOpenPlan: (String) -> Unit,
    viewModel: PlansViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<PlanEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.plans_title),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            CircularIconButton(
                icon = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.plans_new),
                onClick = { showCreate = true },
                filled = true,
            )
        }
        Spacer(Modifier.height(18.dp))

        val visiblePlans = plans.filter { it.archivedAt == null }
        if (visiblePlans.isEmpty()) {
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SectionLabel(stringResource(R.string.plans_section))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.plans_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    PillButton(
                        text = stringResource(R.string.plans_new),
                        onClick = { showCreate = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                visiblePlans.forEach { plan ->
                    PlanCard(
                        plan = plan,
                        onOpen = { onOpenPlan(plan.id) },
                        onActivate = { viewModel.setActive(plan.id) },
                        onDelete = { deleteTarget = plan },
                    )
                }
            }
        }
    }

    if (showCreate) {
        CreatePlanDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, description, type ->
                viewModel.createPlan(name, description, type) { id ->
                    showCreate = false
                    onOpenPlan(id)
                }
            },
        )
    }
    deleteTarget?.let { plan ->
        ConfirmDialog(
            title = stringResource(R.string.plan_delete_title),
            message = stringResource(R.string.plan_delete_message, plan.name),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.deletePlan(plan.id) },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun PlanCard(
    plan: PlanEntity,
    onOpen: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .feedbackClick(onClick = onOpen),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    SectionLabel(
                        stringResource(
                            if (plan.scheduleType == ScheduleType.FIXED_WEEKDAYS) R.string.plan_type_fixed else R.string.plan_type_cyclic,
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    if (!plan.description.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = plan.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                if (plan.isActive) {
                    Text(
                        text = stringResource(R.string.plans_active_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.sage,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!plan.isActive) {
                    TextButton(onClick = onActivate) { Text(stringResource(R.string.plans_activate)) }
                }
                TextButton(onClick = onOpen) { Text(stringResource(R.string.common_edit)) }
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.common_delete), color = colors.danger)
                }
            }
        }
    }
}

@Composable
private fun CreatePlanDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String?, ScheduleType) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ScheduleType.FIXED_WEEKDAYS) }
    ScrollableAlertDialog(
        title = stringResource(R.string.plans_new),
        onDismiss = onDismiss,
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onCreate(name, description, type) },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.plan_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text(stringResource(R.string.plan_desc_label)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        SectionLabel(stringResource(R.string.plan_schedule_type_label), color = colors.textSecondary)
        Spacer(Modifier.height(4.dp))
        SelectableSettingRow(
            title = stringResource(R.string.plan_type_fixed),
            selected = type == ScheduleType.FIXED_WEEKDAYS,
            onClick = { type = ScheduleType.FIXED_WEEKDAYS },
        )
        SelectableSettingRow(
            title = stringResource(R.string.plan_type_cyclic),
            selected = type == ScheduleType.CYCLIC_ROTATION,
            onClick = { type = ScheduleType.CYCLIC_ROTATION },
        )
    }
}
