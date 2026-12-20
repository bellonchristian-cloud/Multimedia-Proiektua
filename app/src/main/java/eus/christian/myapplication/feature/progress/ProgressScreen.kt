package eus.christian.myapplication.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import eus.christian.myapplication.core.designsystem.components.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalConfiguration
import eus.christian.myapplication.core.database.entity.WorkoutSessionEntity
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.MetricCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.SelectableSettingRow
import eus.christian.myapplication.core.designsystem.components.SelectionDropdown
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import eus.christian.myapplication.domain.engine.AchievementEngine
import eus.christian.myapplication.domain.engine.CalendarDayMark
import eus.christian.myapplication.domain.model.CyclePhase
import eus.christian.myapplication.domain.model.CycleState
import eus.christian.myapplication.domain.engine.E1RmFormula
import eus.christian.myapplication.domain.engine.LiftPattern
import eus.christian.myapplication.domain.engine.PeriodConsistency
import eus.christian.myapplication.domain.engine.PrCalculator
import eus.christian.myapplication.domain.engine.StrengthLevel
import eus.christian.myapplication.domain.model.PrType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.feature.plans.cardioTypeLabel
import eus.christian.myapplication.feature.plans.intensityLabel
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(
    onOpenPlans: () -> Unit,
    onOpenWorkout: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.progress_title),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(16.dp))
        ProgressDashboard(
            viewModel = viewModel,
            onOpenWorkout = onOpenWorkout,
            onOpenPlans = onOpenPlans,
            onOpenCalendar = onOpenCalendar,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun StepsSection(
    state: ProgressUiState,
    viewModel: ProgressViewModel,
) {
    var showStepGoals by remember { mutableStateOf(false) }
    val today = state.today
    val todaySteps = state.stepDays.firstOrNull { it.localDate == today }?.steps ?: 0
    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val weekSteps = state.stepDays
        .filter { !it.localDate.isBefore(weekStart) && !it.localDate.isAfter(today) }
        .sumOf { it.steps }

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.steps_title))
        Spacer(Modifier.height(8.dp))
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricCard(
                        label = stringResource(R.string.steps_today_label),
                        value = todaySteps.toString(),
                        supporting = stringResource(R.string.steps_goal_supporting, state.stepDailyGoal),
                        modifier = Modifier.weight(1f),
                    )
                    MetricCard(
                        label = stringResource(R.string.steps_week_label),
                        value = weekSteps.toString(),
                        supporting = stringResource(R.string.steps_goal_supporting, state.stepWeeklyGoal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { showStepGoals = true }) {
                    Text(stringResource(R.string.steps_edit_goals))
                }
            }
        }
    }
    if (showStepGoals) {
        StepGoalsDialog(
            initialDaily = state.stepDailyGoal,
            initialWeekly = state.stepWeeklyGoal,
            onDismiss = { showStepGoals = false },
            onSave = { daily, weekly ->
                viewModel.setStepGoals(daily, weekly)
                showStepGoals = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressDashboard(
    viewModel: ProgressViewModel = hiltViewModel(),
    onOpenWorkout: () -> Unit = {},
    onOpenPlans: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val lang = contentLanguage(configuration.locales[0].language)
    val locale = Locale.forLanguageTag(lang)
    var showCalculator by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var showSessionsList by remember { mutableStateOf(false) }
    var showPrsList by remember { mutableStateOf(false) }
    var expandedSections by remember { mutableStateOf(setOf<String>()) }
    fun toggleSection(id: String) {
        expandedSections = if (id in expandedSections) expandedSections - id else expandedSections + id
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        state.cycleState?.takeIf { it.active }?.let { cycle ->
            CycleStatusCard(cycle)
            Spacer(Modifier.height(14.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricCard(
                label = stringResource(R.string.progress_prs),
                value = state.prs.size.toString(),
                onClick = { showPrsList = true },
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                label = stringResource(R.string.progress_streak),
                value = state.streak.toString(),
                onClick = onOpenCalendar,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PillButton(
                text = stringResource(R.string.tools_open),
                onClick = { showTools = true },
                leadingIcon = Icons.Outlined.Build,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.weight(1f),
            )
            PillButton(
                text = stringResource(R.string.progress_sessions),
                onClick = { showSessionsList = true },
                leadingIcon = Icons.Outlined.Assignment,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        PillButton(
            text = stringResource(R.string.plans_title),
            onClick = onOpenPlans,
            leadingIcon = Icons.Outlined.Assignment,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))
        if (state.muscleVolumes.isNotEmpty()) {
            ProgressSectionHeader(
                title = stringResource(R.string.progress_muscle_volume_title),
                expanded = "muscle_volume" in expandedSections,
                onToggle = { toggleSection("muscle_volume") },
            )
            if ("muscle_volume" in expandedSections) {
                Spacer(Modifier.height(6.dp))
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = stringResource(R.string.progress_muscle_volume_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                    Spacer(Modifier.height(6.dp))
                    state.muscleVolumes.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = viewModel.muscleLabel(item.muscleId, lang),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${item.volumeKg.roundToInt()} kg",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (state.effectiveSets.isNotEmpty()) {
            ProgressSectionHeader(
                title = stringResource(R.string.progress_effective_sets_title),
                expanded = "effective_sets" in expandedSections,
                onToggle = { toggleSection("effective_sets") },
            )
            if ("effective_sets" in expandedSections) {
                Spacer(Modifier.height(6.dp))
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = stringResource(R.string.progress_effective_sets_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                    Spacer(Modifier.height(6.dp))
                    state.effectiveSets.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = viewModel.muscleLabel(item.muscleId, lang),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.progress_effective_sets_split,
                                        formatSetCount(item.directSets),
                                        formatSetCount(item.indirectSets),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textTertiary,
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.progress_effective_sets_value,
                                    formatSetCount(item.totalSets),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(10.dp))
        }

        ProgressSectionHeader(
            title = stringResource(R.string.prs_title),
            expanded = "prs" in expandedSections,
            onToggle = { toggleSection("prs") },
        )
        if ("prs" in expandedSections) {
            Spacer(Modifier.height(6.dp))
            EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                if (state.prs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.prs_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    state.prs.take(6).forEach { pr ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(pr.exerciseName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                Text(
                                    text = "${stringResource(prTypeLabel(pr.type))} · ${pr.weightKg} kg × ${pr.reps}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Text(
                                text = if (pr.type == PrType.MAX_E1RM) "${pr.value.roundToInt()} kg" else pr.value.roundToInt().toString(),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
            }
        }
        Spacer(Modifier.height(10.dp))

        ProgressSectionHeader(
            title = stringResource(R.string.strength_title),
            expanded = "strength" in expandedSections,
            onToggle = { toggleSection("strength") },
        )
        if ("strength" in expandedSections) {
            Spacer(Modifier.height(6.dp))
            EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                if (!state.hasProfile) {
                    Text(
                        text = stringResource(R.string.strength_not_set),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    state.strengthLevels.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(patternLabel(item.pattern)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = item.level?.let { stringResource(strengthLevelLabel(it)) }
                                    ?: stringResource(R.string.strength_none),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
            }
        }
        Spacer(Modifier.height(10.dp))

        if (state.strengthEvolution.isNotEmpty()) {
            ProgressSectionHeader(
                title = stringResource(R.string.strength_evolution_title),
                expanded = "strength_evolution" in expandedSections,
                onToggle = { toggleSection("strength_evolution") },
            )
            if ("strength_evolution" in expandedSections) {
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.strengthEvolution.forEach { exercise ->
                        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                            Column {
                                Text(
                                    text = exercise.exerciseName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.strength_evo_date),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary,
                                    )
                                    Text(
                                        text = stringResource(R.string.strength_evo_set),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary,
                                    )
                                    Text(
                                        text = stringResource(R.string.strength_evo_e1rm),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary,
                                    )
                                }
                                exercise.points.forEach { point ->
                                    val dateText = point.localDate.format(
                                        DateTimeFormatter.ofPattern("d MMM yy", locale),
                                    )
                                    val setText = "${formatEvolutionWeight(point.weightKg)} kg × ${point.reps}"
                                    val e1rmText = "${point.e1rmKg.roundToInt()} kg" +
                                        (point.deltaKg?.let { delta ->
                                            val sign = if (delta >= 0) "+" else ""
                                            " ($sign${delta.roundToInt()})"
                                        } ?: "")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = dateText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                        Text(
                                            text = setText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                        Text(
                                            text = e1rmText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        ProgressSectionHeader(
            title = stringResource(R.string.achievements_title) + " · ${state.unlockedAchievements.size}/${AchievementEngine.allIds.size}",
            expanded = "achievements" in expandedSections,
            onToggle = { toggleSection("achievements") },
        )
        if ("achievements" in expandedSections) {
            Spacer(Modifier.height(6.dp))
            EmberCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AchievementEngine.allIds.forEach { id ->
                    val unlocked = id in state.unlockedAchievements
                    Text(
                        text = stringResource(achievementTitle(id)),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (unlocked) colors.onEmber else colors.textTertiary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (unlocked) colors.accent else colors.mutedFill)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            }
        }
        Spacer(Modifier.height(10.dp))

        ProgressSectionHeader(
            title = stringResource(R.string.history_cardio_section),
            expanded = "cardio" in expandedSections,
            onToggle = { toggleSection("cardio") },
        )
        if ("cardio" in expandedSections) {
        Spacer(Modifier.height(6.dp))
        if (state.cardioLogs.isEmpty()) {
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.history_cardio_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.cardioLogs.take(10).forEach { log ->
                    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
                        Column {
                            SectionLabel(log.localDate.toString())
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(cardioTypeLabel(log.type)),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            val details = buildList {
                                add("${log.durationSec / 60} min")
                                log.distanceKm?.let { add("$it km") }
                                add(stringResource(intensityLabel(log.intensity)))
                            }.joinToString(" · ")
                            Text(details, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showCalculator) {
        OneRepMaxCalculatorDialog(onDismiss = { showCalculator = false })
    }
    if (showProfile) {
        StrengthProfileDialog(
            initialSex = state.sex,
            initialWeight = state.bodyWeightKg,
            onDismiss = { showProfile = false },
            onConfirm = { sex, weight ->
                viewModel.saveProfile(sex, weight)
                showProfile = false
            },
        )
    }
    if (showTools) {
        ToolsDialog(
            hasProfile = state.hasProfile,
            onDismiss = { showTools = false },
            onOpenCalculator = {
                showTools = false
                showCalculator = true
            },
            onOpenStrengthProfile = {
                showTools = false
                showProfile = true
            },
        )
    }
    if (showSessionsList) {
        SessionsListSheet(
            sessions = state.sessions,
            locale = locale,
            onOpenDay = { date ->
                showSessionsList = false
                viewModel.openHistoryDay(date)
            },
            onDismiss = { showSessionsList = false },
        )
    }
    if (showPrsList) {
        PrsListSheet(
            prs = state.prs,
            locale = locale,
            onDismiss = { showPrsList = false },
        )
    }
    HistoryDayHost(
        state = state,
        locale = locale,
        viewModel = viewModel,
        onOpenWorkout = onOpenWorkout,
    )
}

@Composable
private fun ProgressSectionHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onToggle,
        padding = 16.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.section_collapse else R.string.section_expand,
                ),
                tint = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun CycleStatusCard(cycle: CycleState) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            SectionLabel(stringResource(R.string.cycle_status_title))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(cyclePhaseLabel(cycle.phase)),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(2.dp))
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
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.cycle_status_adjustment),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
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

@Composable
fun ConsistencyCard(
    state: ProgressUiState,
    locale: Locale,
    onDayClick: (LocalDate) -> Unit,
    onShiftMonth: (Long) -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
) {
    val colors = LocalExtendedColors.current
    val selectedMonth = state.currentMonth
    var showMonthYearPicker by remember { mutableStateOf(false) }
    val monthConsistency = state.calendarMonthConsistency ?: state.monthly
    val monthLabel = selectedMonth
        .format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    val weekdays = remember(locale) {
        (1..7).map { DayOfWeek.of(it).getDisplayName(TextStyle.NARROW, locale).uppercase(locale) }
    }
    val completedSessionDates = remember(state.sessions, selectedMonth) {
        state.sessions
            .filter { YearMonth.from(it.localDate) == selectedMonth }
            .map { it.localDate }
            .toSet()
    }
    val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    val gestureModifier = Modifier.pointerInput(selectedMonth, state.calendarCanGoNext) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                total += dragAmount
            },
            onDragEnd = {
                if (total > swipeThreshold) {
                    onShiftMonth(-1)
                } else if (total < -swipeThreshold && state.calendarCanGoNext) {
                    onShiftMonth(1)
                }
                total = 0f
            },
            onDragCancel = { total = 0f },
        )
    }

    EmberCard(modifier = Modifier.fillMaxWidth().then(gestureModifier)) {
        Column {
            SectionLabel(stringResource(R.string.consistency_title))
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = stringResource(R.string.consistency_week, adherenceText(state.weekly)),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.consistency_month, adherenceText(monthConsistency)),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.consistency_counts,
                    state.weekly?.completed ?: 0,
                    state.weekly?.justified ?: 0,
                    state.weekly?.unjustified ?: 0,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onShiftMonth(-1) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronLeft,
                        contentDescription = stringResource(R.string.calendar_previous_month),
                        tint = colors.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .feedbackClick(sound = UiSound.SELECTION) { showMonthYearPicker = true }
                        .padding(vertical = 4.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { onShiftMonth(1) },
                    enabled = state.calendarCanGoNext,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = stringResource(R.string.calendar_next_month),
                        tint = if (state.calendarCanGoNext) colors.textSecondary else colors.textTertiary.copy(alpha = 0.4f),
                    )
                }
            }
            val stats = state.calendarMonthStats
            if (stats != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MonthStat(
                        label = stringResource(R.string.progress_sessions),
                        value = stats.workouts.toString(),
                        delta = stats.workoutsDelta,
                        modifier = Modifier.weight(1f),
                    )
                    MonthStat(
                        label = stringResource(R.string.history_day_time),
                        value = formatMonthDuration(stats.durationMinutes),
                        modifier = Modifier.weight(1f),
                    )
                    MonthStat(
                        label = stringResource(R.string.history_day_sets),
                        value = stats.sets.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    MonthStat(
                        label = stringResource(R.string.history_day_volume),
                        value = formatMonthVolume(stats.volumeKg),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { weekday ->
                    Text(
                        text = weekday,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val firstWeekdayOffset = selectedMonth.atDay(1).dayOfWeek.value - 1
            val cells: List<LocalDate?> = List(firstWeekdayOffset) { null } +
                (1..selectedMonth.lengthOfMonth()).map { selectedMonth.atDay(it) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                cells.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(Modifier.weight(1f).height(40.dp))
                            } else {
                                CalendarDayCell(
                                    date = date,
                                    mark = if (date in completedSessionDates) {
                                        CalendarDayMark.COMPLETED
                                    } else {
                                        state.calendarMarks[date]
                                    },
                                    isToday = date == state.today,
                                    isFuture = date.isAfter(state.today),
                                    modifier = Modifier.weight(1f),
                                    onClick = onDayClick,
                                )
                            }
                        }
                        repeat(7 - week.size) {
                            Spacer(Modifier.weight(1f).height(40.dp))
                        }
                    }
                }
            }
            if (monthConsistency != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.consistency_month_summary,
                        monthConsistency.completed,
                        monthConsistency.plannedElapsed,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
    if (showMonthYearPicker) {
        MonthYearPickerDialog(
            selectedMonth = selectedMonth,
            latestMonth = YearMonth.from(state.today),
            locale = locale,
            onSelect = { target ->
                showMonthYearPicker = false
                onSelectMonth(target)
            },
            onDismiss = { showMonthYearPicker = false },
        )
    }
}

@Composable
private fun MonthYearPickerDialog(
    selectedMonth: YearMonth,
    latestMonth: YearMonth,
    locale: Locale,
    onSelect: (YearMonth) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    var selectedYear by remember(selectedMonth) { mutableStateOf(selectedMonth.year) }
    val minYear = minOf(2000, selectedMonth.year)
    val latestYear = maxOf(latestMonth.year, selectedMonth.year)
    val years = remember(minYear, latestYear) { (minYear..latestYear).toList().reversed() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgRaised,
        title = {
            Text(
                text = stringResource(R.string.calendar_pick_month_year),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(stringResource(R.string.calendar_year_label))
                Spacer(Modifier.height(6.dp))
                SelectionDropdown(
                    selected = selectedYear,
                    options = years,
                    onSelect = { selectedYear = it },
                    optionLabel = { it.toString() },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                SectionLabel(stringResource(R.string.calendar_month_label))
                Spacer(Modifier.height(6.dp))
                (1..12).toList().chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { monthNumber ->
                            val month = Month.of(monthNumber)
                            val target = YearMonth.of(selectedYear, monthNumber)
                            val isSelected = target == selectedMonth
                            val isFuture = target.isAfter(latestMonth)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            isSelected -> colors.accentSoft
                                            isFuture -> Color.Transparent
                                            else -> colors.bgRaised2
                                        },
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = when {
                                            isSelected -> colors.accent
                                            isFuture -> colors.border.copy(alpha = 0.4f)
                                            else -> colors.border
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .feedbackClick(enabled = !isFuture, sound = UiSound.SELECTION) { onSelect(target) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val label = month
                                    .getDisplayName(TextStyle.SHORT, locale)
                                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        isFuture -> colors.textTertiary.copy(alpha = 0.4f)
                                        isSelected -> colors.accent
                                        else -> colors.textPrimary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionsListSheet(
    sessions: List<WorkoutSessionEntity>,
    locale: Locale,
    onOpenDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.progress_sessions_list_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(10.dp))
            if (sessions.isEmpty()) {
                Text(
                    text = stringResource(R.string.history_sessions_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.forEach { session ->
                        val minutes = session.startedAt?.let { start ->
                            session.finishedAt?.let { end ->
                                Duration.between(start, end).toMinutes().coerceAtLeast(0).toInt()
                            }
                        } ?: 0
                        val dateLabel = session.localDate
                            .format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.bgRaised2)
                                .feedbackClick(sound = UiSound.SELECTION) { onOpenDay(session.localDate) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.sessionName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildList {
                                    add(dateLabel)
                                    if (minutes > 0) add("${minutes} min")
                                    if (session.isLight) add(stringResource(R.string.workout_light_session))
                                }.joinToString(" · ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = stringResource(R.string.home_view_day),
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrsListSheet(
    prs: List<PrUi>,
    locale: Locale,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.prs_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(10.dp))
            if (prs.isEmpty()) {
                Text(
                    text = stringResource(R.string.prs_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    prs.forEach { pr ->
                        val date = pr.achievedAt
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                            .format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
                        val valueLabel = when (pr.type) {
                            PrType.MAX_E1RM -> "${pr.value.roundToInt()} kg"
                            PrType.MAX_WEIGHT -> "${pr.weightKg.roundToInt()} kg"
                            PrType.MAX_REPS -> "${pr.reps} reps"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.bgRaised2)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pr.exerciseName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${stringResource(prTypeLabel(pr.type))} · " +
                                        "${pr.weightKg} kg × ${pr.reps} · $date",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Text(
                                text = valueLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    delta: Int? = null,
) {
    val colors = LocalExtendedColors.current
    Column(modifier = modifier) {
        SectionLabel(text = label, color = colors.textTertiary)
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
        )
        if (delta != null && delta != 0) {
            Spacer(Modifier.height(1.dp))
            Text(
                text = if (delta > 0) "+$delta" else "$delta",
                style = MaterialTheme.typography.labelSmall,
                color = if (delta > 0) colors.sage else colors.textTertiary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    mark: CalendarDayMark?,
    isToday: Boolean,
    isFuture: Boolean,
    modifier: Modifier = Modifier,
    onClick: (LocalDate) -> Unit,
) {
    val colors = LocalExtendedColors.current
    val bg = when (mark) {
        CalendarDayMark.COMPLETED -> colors.sage
        CalendarDayMark.JUSTIFIED -> colors.warn
        CalendarDayMark.UNJUSTIFIED -> colors.danger
        CalendarDayMark.REST -> colors.mutedFill
        CalendarDayMark.PLANNED -> colors.warn.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val fg = when {
        mark == CalendarDayMark.COMPLETED ||
            mark == CalendarDayMark.JUSTIFIED ||
            mark == CalendarDayMark.UNJUSTIFIED -> colors.onEmber
        mark == CalendarDayMark.REST -> colors.textTertiary
        mark == CalendarDayMark.PLANNED -> colors.warn
        isToday -> colors.textPrimary
        else -> colors.textSecondary
    }
    val borderColor = if (isToday && mark != CalendarDayMark.COMPLETED) colors.accent else null
    Box(
        modifier = modifier
            .height(40.dp)
            .alpha(if (isFuture) 0.45f else 1f)
            .feedbackClick(enabled = !isFuture, sound = UiSound.SELECTION) { onClick(date) },
        contentAlignment = Alignment.Center,
    ) {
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
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
    }
}

private fun formatMonthDuration(minutes: Int): String =
    if (minutes >= 60) "${minutes / 60}h ${(minutes % 60).toString().padStart(2, '0')}m" else "${minutes}m"

private fun formatMonthVolume(kg: Double): String =
    if (kg >= 1000.0) {
        String.format(Locale.ROOT, "%.1f t", kg / 1000.0).replace('.', ',')
    } else {
        "${kg.roundToInt()} kg"
    }

private fun adherenceText(period: PeriodConsistency?): String {
    val pct = period?.adherencePercent ?: return "—"
    return "${pct.roundToInt()} %"
}

@Composable
private fun ToolsDialog(
    hasProfile: Boolean,
    onDismiss: () -> Unit,
    onOpenCalculator: () -> Unit,
    onOpenStrengthProfile: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_title)) },
        text = {
            Column {
                SelectableSettingRow(
                    title = stringResource(R.string.tools_1rm_title),
                    subtitle = stringResource(R.string.tools_1rm_subtitle),
                    selected = false,
                    onClick = onOpenCalculator,
                )
                SelectableSettingRow(
                    title = stringResource(R.string.tools_strength_title),
                    subtitle = stringResource(
                        if (hasProfile) R.string.tools_strength_subtitle else R.string.tools_strength_subtitle_unset,
                    ),
                    selected = false,
                    onClick = onOpenStrengthProfile,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

@Composable
private fun StepGoalsDialog(
    initialDaily: Int,
    initialWeekly: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit,
) {
    var daily by remember { mutableStateOf(initialDaily.toString()) }
    var weekly by remember { mutableStateOf(initialWeekly.toString()) }
    val dailyValue = daily.toIntOrNull()
    val weeklyValue = weekly.toIntOrNull()
    val valid = dailyValue != null && weeklyValue != null &&
        dailyValue in 1_000..100_000 && weeklyValue in 5_000..500_000 && weeklyValue >= dailyValue
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.steps_goals_dialog_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = daily,
                    onValueChange = { daily = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.steps_goal_daily_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = weekly,
                    onValueChange = { weekly = it.filter(Char::isDigit).take(7) },
                    label = { Text(stringResource(R.string.steps_goal_weekly_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (valid) onSave(dailyValue!!, weeklyValue!!) },
                enabled = valid,
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun OneRepMaxCalculatorDialog(onDismiss: () -> Unit) {
    val colors = LocalExtendedColors.current
    var weight by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    var rir by remember { mutableStateOf("") }
    var formula by remember { mutableStateOf(E1RmFormula.EPLEY) }
    val result = PrCalculator.estimatedOneRepMax(
        weightKg = weight.replace(',', '.').toDoubleOrNull(),
        reps = reps.toIntOrNull(),
        rir = rir.toIntOrNull(),
        formula = formula,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pr_calculator_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = { Text(stringResource(R.string.pr_weight_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = reps,
                    onValueChange = { reps = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.pr_reps_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = rir,
                    onValueChange = { rir = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.pr_rir_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                SectionLabel(stringResource(R.string.pr_formula_label))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = formula == E1RmFormula.EPLEY,
                        onClick = { formula = E1RmFormula.EPLEY },
                        label = { Text(stringResource(R.string.pr_formula_epley)) },
                    )
                    FilterChip(
                        selected = formula == E1RmFormula.BRZYCKI,
                        onClick = { formula = E1RmFormula.BRZYCKI },
                        label = { Text(stringResource(R.string.pr_formula_brzycki)) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = result?.let { stringResource(R.string.pr_result, "%.1f".format(Locale.ROOT, it)) }
                        ?: stringResource(R.string.pr_result_invalid),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (result != null) colors.accent else colors.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

@Composable
private fun StrengthProfileDialog(
    initialSex: Sex,
    initialWeight: Double?,
    onDismiss: () -> Unit,
    onConfirm: (Sex, Double) -> Unit,
) {
    var sex by remember { mutableStateOf(initialSex) }
    var weight by remember { mutableStateOf(initialWeight?.toString().orEmpty()) }
    val weightValue = weight.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.strength_config)) },
        text = {
            Column {
                SectionLabel(stringResource(R.string.sex_label))
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sex == Sex.MALE,
                        onClick = { sex = Sex.MALE },
                        label = { Text(stringResource(R.string.sex_male)) },
                    )
                    FilterChip(
                        selected = sex == Sex.FEMALE,
                        onClick = { sex = Sex.FEMALE },
                        label = { Text(stringResource(R.string.sex_female)) },
                    )
                    FilterChip(
                        selected = sex == Sex.UNSPECIFIED,
                        onClick = { sex = Sex.UNSPECIFIED },
                        label = { Text(stringResource(R.string.sex_unspecified)) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = { Text(stringResource(R.string.bodyweight_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (weightValue != null && weightValue > 0) onConfirm(sex, weightValue) },
                enabled = weightValue != null && weightValue > 0,
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

private fun formatSetCount(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)

private fun formatEvolutionWeight(value: Double): String =
    if (kotlin.math.abs(value - value.roundToInt()) < 0.05) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.getDefault(), "%.1f", value)
    }

private fun prTypeLabel(type: PrType): Int = when (type) {
    PrType.MAX_WEIGHT -> R.string.pr_type_weight
    PrType.MAX_E1RM -> R.string.pr_type_e1rm
    PrType.MAX_REPS -> R.string.pr_type_reps
}

private fun patternLabel(pattern: LiftPattern): Int = when (pattern) {
    LiftPattern.BENCH_PRESS -> R.string.pattern_bench
    LiftPattern.SQUAT -> R.string.pattern_squat
    LiftPattern.DEADLIFT -> R.string.pattern_deadlift
    LiftPattern.OVERHEAD_PRESS -> R.string.pattern_ohp
    LiftPattern.PULL_UP -> R.string.pattern_pullup
}

private fun strengthLevelLabel(level: StrengthLevel): Int = when (level) {
    StrengthLevel.BEGINNER -> R.string.strength_level_beginner
    StrengthLevel.NOVICE -> R.string.strength_level_novice
    StrengthLevel.INTERMEDIATE -> R.string.strength_level_intermediate
    StrengthLevel.ADVANCED -> R.string.strength_level_advanced
    StrengthLevel.ELITE -> R.string.strength_level_elite
}

private fun achievementTitle(id: String): Int = when (id) {
    AchievementEngine.FIRST_PLAN -> R.string.achievement_first_plan
    AchievementEngine.FIRST_WORKOUT -> R.string.achievement_first_workout
    AchievementEngine.WORKOUTS_10 -> R.string.achievement_workouts_10
    AchievementEngine.WORKOUTS_50 -> R.string.achievement_workouts_50
    AchievementEngine.WORKOUTS_100 -> R.string.achievement_workouts_100
    AchievementEngine.STREAK_3 -> R.string.achievement_streak_3
    AchievementEngine.STREAK_12 -> R.string.achievement_streak_12
    AchievementEngine.PERFECT_WEEK -> R.string.achievement_perfect_week
    AchievementEngine.CONSISTENT_MONTH -> R.string.achievement_consistent_month
    AchievementEngine.FIRST_PR -> R.string.achievement_first_pr
    AchievementEngine.PR_10 -> R.string.achievement_pr_10
    AchievementEngine.VOLUME_10T -> R.string.achievement_volume_10t
    AchievementEngine.VOLUME_100T -> R.string.achievement_volume_100t
    AchievementEngine.FIRST_CHECKIN -> R.string.achievement_first_checkin
    AchievementEngine.CHECKIN_7 -> R.string.achievement_checkin_7
    AchievementEngine.CHECKIN_30 -> R.string.achievement_checkin_30
    AchievementEngine.STEPS_10K -> R.string.achievement_steps_10k
    AchievementEngine.STEPS_WEEK_70K -> R.string.achievement_steps_week_70k
    AchievementEngine.FIRST_CARDIO -> R.string.achievement_first_cardio
    AchievementEngine.CARDIO_50KM -> R.string.achievement_cardio_50km
    else -> R.string.achievements_title
}
