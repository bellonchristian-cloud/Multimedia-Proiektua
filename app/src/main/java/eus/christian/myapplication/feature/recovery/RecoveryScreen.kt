package eus.christian.myapplication.feature.recovery

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import eus.christian.myapplication.core.designsystem.components.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.core.database.entity.DailyCheckinEntity
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.domain.model.CheckinDirection
import eus.christian.myapplication.domain.model.CheckinReason
import eus.christian.myapplication.domain.model.MuscleRecovery
import eus.christian.myapplication.domain.model.RecoveryStatus
import eus.christian.myapplication.service.CheckinReminderScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecoveryScreen(viewModel: RecoveryViewModel = hiltViewModel()) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val lang = contentLanguage(configuration.locales[0].language)
    val locale = Locale.forLanguageTag(lang)
    val context = LocalContext.current
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsGranted = granted
        if (granted) CheckinReminderScheduler.schedule(context)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.accent)
        }
        return
    }
    val overview = state.overview
    val selected = state.selectedMuscleId?.let { overview?.muscles?.get(it) }
    var allMusclesExpanded by remember { mutableStateOf(false) }
    var expandedGroups by remember { mutableStateOf(setOf<String>()) }
    var historyExpanded by remember { mutableStateOf(false) }
    var expandedHistoryDays by remember { mutableStateOf(setOf<LocalDate>()) }
    var pendingDelete by remember { mutableStateOf<DailyCheckinEntity?>(null) }
    LaunchedEffect(state.selectedMuscleId) {
        val groupId = state.selectedMuscleId?.let { muscleSectionByMuscle[it] }
        if (groupId != null && groupId !in expandedGroups) {
            expandedGroups = expandedGroups + groupId
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.recovery_title),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(14.dp))

        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.side == "front",
                        onClick = { viewModel.selectSide("front") },
                        label = { Text(stringResource(R.string.recovery_side_front)) },
                    )
                    FilterChip(
                        selected = state.side == "back",
                        onClick = { viewModel.selectSide("back") },
                        label = { Text(stringResource(R.string.recovery_side_back)) },
                    )
                }
                Spacer(Modifier.height(6.dp))
                val bodyAsset = state.bodyAsset
                if (bodyAsset != null && overview != null) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val mapHeight = muscleMapHeight(maxWidth, bodyAsset.viewBox)
                        MuscleMapCanvas(
                            asset = bodyAsset,
                            recovery = overview.muscles,
                            selectedMuscleId = state.selectedMuscleId,
                            onMuscleClick = viewModel::selectMuscle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(mapHeight),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                RecoveryGradientLegend()
            }
        }

        val recentFailureSets = overview?.recentFailureSets ?: 0
        if (recentFailureSets >= RecoveryEngine.FAILURE_SETS_WARNING_THRESHOLD) {
            Spacer(Modifier.height(14.dp))
            EmberCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                Column {
                    Text(
                        text = stringResource(R.string.recovery_failure_warning_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.warn,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.recovery_failure_warning_body,
                            recentFailureSets,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        if (selected != null) {
            val label = viewModel.muscleLabel(selected.muscleId, lang)
            val groupId = RecoveryEngine.groupIdFor(selected.muscleId)
            val groupRecovery = overview?.let { current ->
                groupId?.let { RecoveryEngine.groupRecovery(current.muscles, it) }
            }
            val showGroupBar = groupId != null && groupRecovery != null
            val showPartBar = showGroupBar && selected.muscleId != groupId
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SectionLabel(stringResource(R.string.recovery_muscle_detail))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    when {
                        showGroupBar && groupId != null && groupRecovery != null -> {
                            RecoveryBarSummary(
                                title = stringResource(R.string.recovery_group_bar, viewModel.muscleLabel(groupId, lang)),
                                recovery = groupRecovery,
                            )
                            if (showPartBar) {
                                Spacer(Modifier.height(10.dp))
                                RecoveryBarSummary(
                                    title = stringResource(R.string.recovery_part_bar, label),
                                    recovery = selected,
                                )
                            }
                        }
                        else -> {
                            RecoveryBarSummary(
                                title = stringResource(R.string.recovery_general_bar),
                                recovery = selected,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    selected.lastTrainedAt?.let { instant ->
                        Spacer(Modifier.height(4.dp))
                        val formatter = DateTimeFormatter.ofPattern("d MMM HH:mm", locale)
                        val local = instant.atZone(ZoneId.systemDefault()).format(formatter)
                        Text(
                            text = stringResource(R.string.recovery_last_trained, local),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PillButton(
                        text = stringResource(R.string.recovery_checkin_for_muscle),
                        onClick = viewModel::startCheckinForSelected,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        val allMuscleCount = viewModel.allMuscleIds.size
        val checkinDoneToday = overview != null && overview.checkedToday.size >= allMuscleCount
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                SectionLabel(stringResource(R.string.recovery_checkin_title))
                Spacer(Modifier.height(6.dp))
                if (checkinDoneToday) {
                    Text(
                        text = stringResource(R.string.recovery_checkin_done_today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.recovery_checkin_body_all),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    PillButton(
                        text = stringResource(R.string.recovery_checkin_start),
                        onClick = viewModel::startCheckin,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!notificationsGranted) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            notificationsGranted = true
                            CheckinReminderScheduler.schedule(context)
                        }
                    }) {
                        Text(stringResource(R.string.recovery_enable_reminder))
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        EmberCard(
            modifier = Modifier
                .fillMaxWidth()
                .feedbackClick { allMusclesExpanded = !allMusclesExpanded },
            padding = 12.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.recovery_all_muscles),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (allMusclesExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = stringResource(
                        if (allMusclesExpanded) R.string.recovery_all_muscles_collapse else R.string.recovery_all_muscles_expand,
                    ),
                    tint = colors.textSecondary,
                )
            }
        }
        if (allMusclesExpanded) {
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            muscleListSections.forEach { section ->
                val expanded = section.id in expandedGroups
                val sectionRecovery = if (section.hasParts) {
                    overview?.let { RecoveryEngine.groupRecovery(it.muscles, section.id) }
                } else {
                    overview?.muscles?.get(section.id)
                }
                val sectionPct = sectionRecovery?.recoveryPercent?.roundToInt() ?: 100
                val sectionSelected = state.selectedMuscleId in section.allMuscleIds
                EmberCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .feedbackClick {
                            expandedGroups = if (expanded) {
                                expandedGroups - section.id
                            } else {
                                expandedGroups + section.id
                            }
                        },
                    padding = 12.dp,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    recoveryColor(
                                        sectionRecovery,
                                        colors.danger,
                                        colors.warn,
                                        colors.sage,
                                        colors.mutedFill,
                                    ),
                                ),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = viewModel.muscleLabel(section.id, lang),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (sectionSelected) colors.accent else colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "$sectionPct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.size(4.dp))
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(
                                if (expanded) R.string.recovery_group_collapse else R.string.recovery_group_expand,
                            ),
                            tint = colors.textSecondary,
                        )
                    }
                }
                if (expanded) {
                    val childIds = if (section.hasParts) section.partIds else listOf(section.id)
                    Column(
                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        childIds.forEach { id ->
                            MuscleListRow(
                                label = viewModel.muscleLabel(id, lang),
                                recovery = overview?.muscles?.get(id),
                                selected = state.selectedMuscleId == id,
                                onClick = { viewModel.selectMuscle(id) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        }

        Spacer(Modifier.height(18.dp))
        val history = overview?.recentCheckins.orEmpty()
        val historyByDay = remember(history) {
            history.groupBy { it.localDate }.toSortedMap(compareByDescending { it })
        }
        LaunchedEffect(historyExpanded, history.firstOrNull()?.localDate) {
            if (historyExpanded && expandedHistoryDays.isEmpty()) {
                historyByDay.keys.firstOrNull()?.let { expandedHistoryDays = setOf(it) }
            }
        }
        EmberCard(
            modifier = Modifier
                .fillMaxWidth()
                .feedbackClick { historyExpanded = !historyExpanded },
            padding = 12.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.recovery_history_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (historyExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = stringResource(
                        if (historyExpanded) R.string.recovery_history_collapse else R.string.recovery_history_expand,
                    ),
                    tint = colors.textSecondary,
                )
            }
        }
        if (historyExpanded) {
            Spacer(Modifier.height(8.dp))
            if (history.isEmpty()) {
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.recovery_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    historyByDay.forEach { (date, entries) ->
                        val dayExpanded = date in expandedHistoryDays
                        EmberCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .feedbackClick {
                                    expandedHistoryDays = if (dayExpanded) {
                                        expandedHistoryDays - date
                                    } else {
                                        expandedHistoryDays + date
                                    }
                                },
                            padding = 12.dp,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = date.format(
                                            DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", locale),
                                        ).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = stringResource(R.string.recovery_history_day_count, entries.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textTertiary,
                                    )
                                }
                                Icon(
                                    imageVector = if (dayExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = stringResource(
                                        if (dayExpanded) R.string.recovery_group_collapse else R.string.recovery_group_expand,
                                    ),
                                    tint = colors.textSecondary,
                                )
                            }
                        }
                        if (dayExpanded) {
                            Column(
                                modifier = Modifier.padding(start = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                entries.forEach { item ->
                                    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                                        Column {
                                            SectionLabel(viewModel.muscleLabel(item.muscleId, lang))
                                            Spacer(Modifier.height(4.dp))
                                            val base = stringResource(
                                                R.string.recovery_history_predicted,
                                                item.predictedRecovery.roundToInt(),
                                            )
                                            val detail = if (item.isAccurate) {
                                                stringResource(R.string.recovery_history_accurate)
                                            } else {
                                                stringResource(
                                                    R.string.recovery_history_reason,
                                                    item.reasonCode?.let {
                                                        stringResource(checkinReasonLabel(it))
                                                    } ?: stringResource(R.string.skip_reason_other),
                                                )
                                            }
                                            Text(
                                                text = "$base · $detail",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                            )
                                            if (!item.isAccurate) {
                                                item.perceivedRecovery?.let { perceived ->
                                                    Text(
                                                        text = stringResource(
                                                            R.string.recovery_history_perceived,
                                                            perceived.roundToInt(),
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textTertiary,
                                                    )
                                                }
                                            }
                                            item.note?.takeIf { it.isNotBlank() }?.let { note ->
                                                Text(
                                                    text = note,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textTertiary,
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                            ) {
                                                TextButton(onClick = { viewModel.startEditCheckin(item) }) {
                                                    Text(stringResource(R.string.recovery_checkin_edit))
                                                }
                                                TextButton(onClick = { pendingDelete = item }) {
                                                    Text(stringResource(R.string.recovery_checkin_delete))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    val dialog = state.checkin
    if (dialog != null) {
        CheckinDialog(
            dialog = dialog,
            saving = state.checkinSaving,
            labelFor = { id -> viewModel.muscleLabel(id, lang) },
            initialExpandedGroup = dialog.focusMuscleId
                ?.let { muscleSectionByMuscle[it] }
                ?: state.selectedMuscleId?.let { muscleSectionByMuscle[it] },
            onToggleAdjusted = viewModel::setCheckinAdjusted,
            onDirection = viewModel::setCheckinDirection,
            onPerceivedPercent = viewModel::setCheckinPerceivedPercent,
            onReason = viewModel::setCheckinReason,
            onNote = viewModel::setCheckinNote,
            onToggleGroupAdjusted = viewModel::setGroupAdjusted,
            onGroupDirection = viewModel::setGroupDirection,
            onGroupPerceivedPercent = viewModel::setGroupPerceivedPercent,
            onGroupReason = viewModel::setGroupReason,
            onGroupNote = viewModel::setGroupNote,
            onConfirm = viewModel::confirmCheckin,
            onDismiss = viewModel::dismissCheckin,
        )
    }

    val editing = state.editingCheckin
    if (editing != null) {
        CheckinEditDialog(
            edit = editing,
            saving = state.historySaving,
            labelFor = { id -> viewModel.muscleLabel(id, lang) },
            onAccurate = viewModel::setEditAccurate,
            onDirection = viewModel::setEditDirection,
            onPerceivedPercent = viewModel::setEditPerceivedPercent,
            onReason = viewModel::setEditReason,
            onNote = viewModel::setEditNote,
            onConfirm = viewModel::confirmEditCheckin,
            onDismiss = viewModel::dismissEditCheckin,
        )
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { if (!state.historySaving) pendingDelete = null },
            title = { Text(stringResource(R.string.recovery_checkin_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.recovery_checkin_delete_body,
                        "${deleteTarget.localDate} · ${viewModel.muscleLabel(deleteTarget.muscleId, lang)}",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCheckin(deleteTarget.id)
                        pendingDelete = null
                    },
                    enabled = !state.historySaving,
                ) {
                    Text(stringResource(R.string.recovery_checkin_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    enabled = !state.historySaving,
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun MuscleListRow(
    label: String,
    recovery: MuscleRecovery?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    val pct = recovery?.recoveryPercent?.roundToInt() ?: 100
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .feedbackClick(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(recoveryColor(recovery, colors.danger, colors.warn, colors.sage, colors.mutedFill)),
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = "$label · $pct%",
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecoveryBarSummary(
    title: String,
    recovery: MuscleRecovery,
) {
    val colors = LocalExtendedColors.current
    val percent = recovery.recoveryPercent.roundToInt()
    val fraction = (recovery.recoveryPercent / 100.0).toFloat().coerceIn(0f, 1f)
    val barColor = recoveryColor(recovery, colors.danger, colors.warn, colors.sage, colors.mutedFill)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.recovery_percent, percent) + " · " + stringResource(recoveryStatusLabel(recovery.status)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.bgRaised2),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(9.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun RecoveryGradientLegend() {
    val colors = LocalExtendedColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(colors.danger, colors.warn, colors.sage),
                    ),
                ),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.recovery_status_fatigued),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
            Text(
                text = stringResource(R.string.recovery_status_partial),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
            Text(
                text = stringResource(R.string.recovery_status_recovered),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
        }
    }
}

private fun recoveryStatusLabel(status: RecoveryStatus): Int = when (status) {
    RecoveryStatus.RECOVERED -> R.string.recovery_status_recovered
    RecoveryStatus.PARTIAL -> R.string.recovery_status_partial
    RecoveryStatus.FATIGUED -> R.string.recovery_status_fatigued
}

private fun checkinReasonLabel(reason: CheckinReason): Int = when (reason) {
    CheckinReason.SLEEP -> R.string.recovery_reason_sleep
    CheckinReason.CALORIES -> R.string.recovery_reason_calories
    CheckinReason.OTHER_EFFORT -> R.string.recovery_reason_other_effort
    CheckinReason.STRESS -> R.string.recovery_reason_stress
    CheckinReason.ILLNESS -> R.string.recovery_reason_illness
    CheckinReason.NO_REASON -> R.string.recovery_reason_none
}

@Composable
private fun CheckinEditDialog(
    edit: CheckinEditState,
    saving: Boolean,
    labelFor: (String) -> String,
    onAccurate: (Boolean) -> Unit,
    onDirection: (CheckinDirection) -> Unit,
    onPerceivedPercent: (Int) -> Unit,
    onReason: (CheckinReason) -> Unit,
    onNote: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val predicted = edit.checkin.predictedRecovery.roundToInt()
    val effective = if (edit.isAccurate) {
        predicted
    } else {
        edit.perceivedRecovery.roundToInt().coerceIn(0, 100)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.recovery_checkin_edit_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "${edit.checkin.localDate} · ${labelFor(edit.checkin.muscleId)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                val valueText = if (edit.isAccurate) {
                    stringResource(R.string.recovery_checkin_predicted, predicted)
                } else {
                    stringResource(R.string.recovery_checkin_predicted, predicted) + " → " +
                        stringResource(R.string.recovery_checkin_predicted, effective)
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (edit.isAccurate) colors.textSecondary else colors.accent,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CheckinChoiceChip(
                        text = stringResource(R.string.recovery_checkin_accurate),
                        selected = edit.isAccurate,
                        onClick = { onAccurate(true) },
                    )
                    CheckinChoiceChip(
                        text = stringResource(R.string.recovery_checkin_not_accurate),
                        selected = !edit.isAccurate,
                        onClick = { onAccurate(false) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.recovery_checkin_algorithm_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                if (!edit.isAccurate) {
                    Spacer(Modifier.height(6.dp))
                    CheckinAdjustmentControls(
                        predictedPercent = predicted,
                        perceivedPercent = effective,
                        direction = edit.direction,
                        reason = edit.reason,
                        note = edit.note,
                        onDirection = onDirection,
                        onPerceivedPercent = onPerceivedPercent,
                        onReason = onReason,
                        onNote = onNote,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckinDialog(
    dialog: CheckinDialogState,
    saving: Boolean,
    labelFor: (String) -> String,
    initialExpandedGroup: String?,
    onToggleAdjusted: (String, Boolean) -> Unit,
    onDirection: (String, CheckinDirection) -> Unit,
    onPerceivedPercent: (String, Int) -> Unit,
    onReason: (String, CheckinReason) -> Unit,
    onNote: (String, String) -> Unit,
    onToggleGroupAdjusted: (String, Boolean) -> Unit,
    onGroupDirection: (String, CheckinDirection) -> Unit,
    onGroupPerceivedPercent: (String, Int) -> Unit,
    onGroupReason: (String, CheckinReason) -> Unit,
    onGroupNote: (String, String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val entriesById = remember(dialog.entries) {
        dialog.entries.associateBy { it.muscle.muscleId }
    }
    val groupsById = remember(dialog.groups) {
        dialog.groups.associateBy { it.groupId }
    }
    var expandedGroups by remember {
        mutableStateOf(
            buildSet {
                initialExpandedGroup?.let { add(it) }
                muscleListSections.forEach { section ->
                    if (section.hasParts && section.allMuscleIds.any { id ->
                            entriesById[id]?.muscle?.recoveryPercent?.let { it < 100.0 } == true
                        }
                    ) {
                        add(section.id)
                    }
                }
            },
        )
    }
    var expandedParts by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.recovery_checkin_dialog_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.recovery_checkin_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.recovery_checkin_algorithm_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                muscleListSections.forEach { section ->
                    val expanded = section.id in expandedGroups
                    val groupEntry = groupsById[section.id] ?: CheckinGroupState(section.id)
                    val groupMuscles = section.allMuscleIds.mapNotNull { entriesById[it] }
                    val groupBaseAvg = if (groupMuscles.isEmpty()) {
                        100.0
                    } else {
                        groupMuscles.sumOf { it.muscle.recoveryPercent } / groupMuscles.size
                    }
                    val groupPerceived = groupEntry.effectivePerceivedPercent(groupBaseAvg)
                    val groupEffectiveAvg = if (groupEntry.adjusted) groupPerceived else groupBaseAvg
                    val groupDelta = if (groupEntry.adjusted) groupPerceived - groupBaseAvg else 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .feedbackClick {
                                expandedGroups = if (expanded) {
                                    expandedGroups - section.id
                                } else {
                                    expandedGroups + section.id
                                }
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    recoveryColorForPercent(
                                        groupBaseAvg,
                                        colors.danger,
                                        colors.warn,
                                        colors.sage,
                                        colors.mutedFill,
                                    ),
                                ),
                        )
                        Spacer(Modifier.size(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = labelFor(section.id),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            val groupValue = if (groupEntry.adjusted) {
                                stringResource(R.string.recovery_checkin_predicted, groupBaseAvg.roundToInt()) + " → " +
                                    stringResource(R.string.recovery_checkin_predicted, groupEffectiveAvg.roundToInt())
                            } else {
                                stringResource(R.string.recovery_checkin_predicted, groupBaseAvg.roundToInt())
                            }
                            Text(
                                text = groupValue,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (groupEntry.adjusted) colors.accent else colors.textSecondary,
                            )
                        }
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(
                                if (expanded) R.string.recovery_group_collapse else R.string.recovery_group_expand,
                            ),
                            tint = colors.textSecondary,
                        )
                    }
                    if (expanded) {
                        Column(modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                CheckinChoiceChip(
                                    text = stringResource(R.string.recovery_checkin_accurate),
                                    selected = !groupEntry.adjusted,
                                    onClick = { onToggleGroupAdjusted(section.id, false) },
                                )
                                CheckinChoiceChip(
                                    text = stringResource(R.string.recovery_checkin_not_accurate),
                                    selected = groupEntry.adjusted,
                                    onClick = { onToggleGroupAdjusted(section.id, true) },
                                )
                            }
                            if (groupEntry.adjusted) {
                                Spacer(Modifier.height(4.dp))
                                CheckinAdjustmentControls(
                                    predictedPercent = groupBaseAvg.roundToInt(),
                                    perceivedPercent = groupPerceived.roundToInt().coerceIn(0, 100),
                                    direction = groupEntry.direction,
                                    reason = groupEntry.reason,
                                    note = groupEntry.note,
                                    onDirection = { onGroupDirection(section.id, it) },
                                    onPerceivedPercent = { onGroupPerceivedPercent(section.id, it) },
                                    onReason = { onGroupReason(section.id, it) },
                                    onNote = { onGroupNote(section.id, it) },
                                )
                            }
                            if (section.hasParts) {
                                Spacer(Modifier.height(4.dp))
                                section.partIds.forEach { id ->
                                    val entry = entriesById[id] ?: return@forEach
                                    CheckinMuscleEntry(
                                        entry = entry,
                                        label = labelFor(id),
                                        groupEntry = groupEntry,
                                        groupDeltaPercent = groupDelta,
                                        expanded = id in expandedParts,
                                        onToggleExpanded = {
                                            expandedParts = if (id in expandedParts) {
                                                expandedParts - id
                                            } else {
                                                expandedParts + id
                                            }
                                        },
                                        onToggleAdjusted = { adjusted -> onToggleAdjusted(id, adjusted) },
                                        onDirection = { direction -> onDirection(id, direction) },
                                        onPerceivedPercent = { percent -> onPerceivedPercent(id, percent) },
                                        onReason = { reason -> onReason(id, reason) },
                                        onNote = { note -> onNote(id, note) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckinChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(if (selected) colors.accent else colors.bgRaised2)
            .feedbackClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onEmber else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CheckinAdjustmentControls(
    predictedPercent: Int,
    perceivedPercent: Int,
    direction: CheckinDirection,
    reason: CheckinReason,
    note: String,
    onDirection: (CheckinDirection) -> Unit,
    onPerceivedPercent: (Int) -> Unit,
    onReason: (CheckinReason) -> Unit,
    onNote: (String) -> Unit,
) {
    val colors = LocalExtendedColors.current
    val sliderDescription = stringResource(R.string.recovery_checkin_slider_description)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = direction == CheckinDirection.LESS_RECOVERED,
                onClick = { onDirection(CheckinDirection.LESS_RECOVERED) },
                label = { Text(stringResource(R.string.recovery_checkin_less_recovered)) },
            )
            FilterChip(
                selected = direction == CheckinDirection.MORE_RECOVERED,
                onClick = { onDirection(CheckinDirection.MORE_RECOVERED) },
                label = { Text(stringResource(R.string.recovery_checkin_more_recovered)) },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.recovery_checkin_slider_predicted, predictedPercent) + " · " +
                stringResource(R.string.recovery_checkin_slider_perceived, perceivedPercent),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        Slider(
            value = perceivedPercent.toFloat().coerceIn(0f, 100f),
            onValueChange = { onPerceivedPercent(it.roundToInt().coerceIn(0, 100)) },
            valueRange = 0f..100f,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = sliderDescription },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.recovery_checkin_reason_informative),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(2.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CheckinReason.entries.forEach { item ->
                FilterChip(
                    selected = reason == item,
                    onClick = { onReason(item) },
                    label = { Text(stringResource(checkinReasonLabel(item))) },
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(
                if (reason == CheckinReason.NO_REASON) {
                    R.string.recovery_checkin_reason_calibrates
                } else {
                    R.string.recovery_checkin_reason_explains
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = note,
            onValueChange = onNote,
            label = { Text(stringResource(R.string.skip_note_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckinMuscleEntry(
    entry: CheckinEntryState,
    label: String,
    groupEntry: CheckinGroupState,
    groupDeltaPercent: Double,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleAdjusted: (Boolean) -> Unit,
    onDirection: (CheckinDirection) -> Unit,
    onPerceivedPercent: (Int) -> Unit,
    onReason: (CheckinReason) -> Unit,
    onNote: (String) -> Unit,
) {
    val colors = LocalExtendedColors.current
    val predicted = entry.muscle.recoveryPercent.roundToInt()
    val adjustedByGroup = !entry.adjusted && groupEntry.adjusted
    val effectiveAdjusted = entry.adjusted || adjustedByGroup
    val perceived = when {
        entry.adjusted -> entry.perceivedRecovery.roundToInt().coerceIn(0, 100)
        adjustedByGroup -> (entry.muscle.recoveryPercent + groupDeltaPercent)
            .coerceIn(0.0, 100.0)
            .roundToInt()
        else -> predicted
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .feedbackClick(onClick = onToggleExpanded)
                .padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(recoveryColor(entry.muscle, colors.danger, colors.warn, colors.sage, colors.mutedFill)),
            )
            Spacer(Modifier.size(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                val valueText = if (effectiveAdjusted) {
                    stringResource(R.string.recovery_checkin_predicted, predicted) + " → " +
                        stringResource(R.string.recovery_checkin_predicted, perceived)
                } else {
                    stringResource(R.string.recovery_checkin_predicted, predicted)
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (effectiveAdjusted) colors.accent else colors.textSecondary,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.recovery_group_collapse else R.string.recovery_group_expand,
                ),
                tint = colors.textSecondary,
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(start = 16.dp, bottom = 4.dp)) {
                if (groupEntry.adjusted) {
                    Text(
                        text = stringResource(R.string.recovery_checkin_not_accurate),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CheckinChoiceChip(
                            text = stringResource(R.string.recovery_checkin_accurate),
                            selected = !entry.adjusted,
                            onClick = { onToggleAdjusted(false) },
                        )
                        CheckinChoiceChip(
                            text = stringResource(R.string.recovery_checkin_not_accurate),
                            selected = entry.adjusted,
                            onClick = { onToggleAdjusted(true) },
                        )
                    }
                }
                if (entry.adjusted) {
                    Spacer(Modifier.height(4.dp))
                    CheckinAdjustmentControls(
                        predictedPercent = predicted,
                        perceivedPercent = entry.perceivedRecovery.roundToInt().coerceIn(0, 100),
                        direction = entry.direction,
                        reason = entry.reason,
                        note = entry.note,
                        onDirection = onDirection,
                        onPerceivedPercent = onPerceivedPercent,
                        onReason = onReason,
                        onNote = onNote,
                    )
                }
            }
        }
    }
}
