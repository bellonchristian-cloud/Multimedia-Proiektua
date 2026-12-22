package eus.christian.myapplication.feature.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.CardioLogEntity
import eus.christian.myapplication.domain.model.ExerciseChoice
import eus.christian.myapplication.domain.engine.BodyWeightLoad
import eus.christian.myapplication.domain.model.LastPerformanceSet
import eus.christian.myapplication.domain.model.SessionExerciseData
import eus.christian.myapplication.domain.model.SessionSetData
import eus.christian.myapplication.domain.model.SessionVolumeComparison
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.components.ToggleSettingRow
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.feedback.rememberFeedback
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.feature.common.ConfirmDialog
import eus.christian.myapplication.feature.common.ExerciseTimerDialog
import eus.christian.myapplication.feature.exercises.ExerciseThumbnail
import eus.christian.myapplication.feature.plans.cardioTypeLabel
import eus.christian.myapplication.feature.plans.intensityLabel
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private data class WorkoutSetDraft(
    val weightKg: Double?,
    val reps: Int?,
    val rir: Int?,
    val notes: String? = null,
    val repsRight: Int? = null,
)

private fun defaultWorkoutDraft(setData: SessionSetData, defaultTargetRir: Int): WorkoutSetDraft {
    val reps = setData.log?.reps ?: setData.set.repMax
    return WorkoutSetDraft(
        weightKg = setData.log?.weightKg ?: setData.set.targetWeightKg,
        reps = reps,
        rir = setData.log?.rir ?: setData.set.targetRir ?: defaultTargetRir,
        notes = setData.log?.notes,
        repsRight = if (setData.set.isPerSide) setData.log?.repsRight ?: reps else null,
    )
}

private sealed interface PickerMode {
    data object Add : PickerMode
    data class Swap(val sessionExerciseId: String) : PickerMode
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val lang = contentLanguage(configuration.locales[0].language)
    val locale = Locale.forLanguageTag(lang)

    var showFinishConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showCardioDialog by remember { mutableStateOf(false) }
    var showExerciseSheet by remember { mutableStateOf(false) }
    var showExerciseTimerDialog by remember { mutableStateOf(false) }
    var showSetOptionsId by remember { mutableStateOf<String?>(null) }
    var showComparison by remember { mutableStateOf(false) }
    var showRirEditId by remember { mutableStateOf<String?>(null) }
    var pickerMode by remember { mutableStateOf<PickerMode?>(null) }
    var pickerQuery by remember { mutableStateOf("") }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularIconButton(
                    icon = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.common_back),
                    onClick = onBack,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.workout_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )
            }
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

    val exercises = detail.exercises
    val selected = exercises.firstOrNull { it.exercise.id == state.selectedExerciseId }
        ?: exercises.firstOrNull()
    val selectedIndex = exercises.indexOfFirst { it.exercise.id == selected?.exercise?.id }
    val selectedInfo = selected?.let { state.exerciseInfo[it.exercise.exerciseId] }
    val selectedIsBodyWeight = BodyWeightLoad.isBodyWeightExercise(selectedInfo?.equipment)
    val activeSet = selected?.sets?.firstOrNull { it.log?.completed != true }
    val session = detail.session

    val drafts = remember(session.id) { mutableStateMapOf<String, WorkoutSetDraft>() }
    var genericRir by remember(session.id) {
        mutableStateOf(
            detail.exercises.flatMap { it.sets }
                .mapNotNull { it.log?.rir ?: it.set.targetRir }
                .firstOrNull()
                ?.coerceIn(0, 10) ?: state.defaultTargetRir,
        )
    }
    val applyGenericRir: (Int) -> Unit = { next ->
        val value = next.coerceIn(0, 10)
        genericRir = value
        detail.exercises.flatMap { it.sets }.forEach { setData ->
            val current = drafts[setData.set.id] ?: defaultWorkoutDraft(setData, state.defaultTargetRir)
            drafts[setData.set.id] = current.copy(rir = value)
        }
        viewModel.applyRirToAllLogs(value)
    }
    LaunchedEffect(detail) {
        detail.exercises.flatMap { it.sets }.forEach { setData ->
            if (setData.set.id !in drafts) {
                drafts[setData.set.id] = defaultWorkoutDraft(setData, state.defaultTargetRir)
            }
        }
    }

    LaunchedEffect(pickerMode == null) {
        if (pickerMode == null) pickerQuery = ""
    }
    LaunchedEffect(pickerMode, pickerQuery, lang) {
        if (pickerMode != null) {
            delay(250)
            viewModel.searchExercises(pickerQuery, lang)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.pageBg)) {
        // Cabecera fija estilo GymMane
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularIconButton(
                    icon = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.common_back),
                    onClick = onBack,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (state.paused) colors.warn else colors.sage),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.workout_status_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatElapsed(state.elapsedSec),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                CircularIconButton(
                    icon = if (state.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    contentDescription = stringResource(
                        if (state.paused) R.string.workout_resume else R.string.workout_pause,
                    ),
                    onClick = viewModel::togglePause,
                    filled = state.paused,
                )
                Spacer(Modifier.width(6.dp))
                CircularIconButton(
                    icon = Icons.Outlined.FormatListBulleted,
                    contentDescription = stringResource(R.string.workout_exercise_list),
                    onClick = { showExerciseSheet = true },
                )
            }
            Spacer(Modifier.height(8.dp))
            if (exercises.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    exercises.forEach { item ->
                        val completed = item.sets.isNotEmpty() && item.sets.all { it.log?.completed == true }
                        val isSelected = item.exercise.id == selected?.exercise?.id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    when {
                                        completed -> colors.sage
                                        isSelected -> colors.accent
                                        else -> colors.bgRaised2
                                    },
                                ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selected != null && selectedIndex >= 0) {
                        stringResource(R.string.workout_exercise_progress, selectedIndex + 1, exercises.size)
                    } else {
                        stringResource(R.string.workout_section)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
                Text(
                    text = formatWeight(detail.exercises.sumOf { ex ->
                        val isBodyWeight = BodyWeightLoad.isBodyWeightExercise(
                            state.exerciseInfo[ex.exercise.exerciseId]?.equipment,
                        )
                        ex.sets.sumOf { s ->
                            if (s.log?.completed == true && s.set.setType != SetType.WARMUP) {
                                val left = s.log.reps ?: 0
                                val right = s.log.repsRight ?: left
                                val effectiveWeight = BodyWeightLoad.effectiveWeightKg(
                                    enteredWeightKg = s.log.weightKg,
                                    bodyWeightKg = state.bodyWeightKg,
                                    isBodyWeight = isBodyWeight,
                                )
                                effectiveWeight * if (s.set.isPerSide) left + right else left
                            } else {
                                0.0
                            }
                        }
                    }) + " kg",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (selected == null) {
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            text = stringResource(R.string.session_exercises_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                        PillButton(
                            text = stringResource(R.string.workout_add_exercise_short),
                            onClick = { pickerMode = PickerMode.Add },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Text(
                    text = selected.displayName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val muscle = viewModel.muscleLabel(selectedInfo?.primaryMuscleId, lang) ?: selectedInfo?.target
                    if (!muscle.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(colors.bgRaised2)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(muscle, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                            .feedbackClick { pickerMode = PickerMode.Swap(selected.exercise.id) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.workout_swap_exercise),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                val last = state.lastPerformance[selected.exercise.exerciseId].orEmpty()
                if (last.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.workout_last_prefix) + " " +
                            formatLastPerformance(last, selectedIsBodyWeight, state.bodyWeightKg),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                val nextText = nextTargetText(selected, last, selectedIsBodyWeight, state.bodyWeightKg)
                if (nextText != null) {
                    Text(
                        text = stringResource(R.string.workout_next_prefix) + " " + nextText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accent,
                    )
                }
                if (selectedIsBodyWeight) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = state.bodyWeightKg?.let {
                            stringResource(R.string.workout_bodyweight_base_hint, formatWeight(it))
                        } ?: stringResource(R.string.workout_bodyweight_no_base_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.height(10.dp))

                val mediaAsset = selectedInfo?.gifAsset?.takeIf { it.isNotBlank() }
                    ?: selectedInfo?.imageAsset?.takeIf { it.isNotBlank() }
                if (mediaAsset != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.bgRaised)
                            .border(1.dp, colors.border, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = "file:///android_asset/$mediaAsset",
                            contentDescription = selected.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (state.restRunning || state.restRemainingSec > 0) {
                    RestTimerCard(
                        remainingSec = state.restRemainingSec,
                        totalSec = state.restTotalSec,
                        completedSets = selected.sets.count { it.log?.completed == true },
                        totalSets = selected.sets.size,
                        onAdjust = viewModel::adjustRest,
                        onSkip = viewModel::skipRest,
                    )
                    Spacer(Modifier.height(10.dp))
                }

                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.workout_generic_rir),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            StepButton(text = "−", onClick = { applyGenericRir(genericRir - 1) })
                            Text(
                                text = genericRir.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(28.dp),
                            )
                            StepButton(text = "+", onClick = { applyGenericRir(genericRir + 1) })
                        }
                        val hasSidedSets = selected.sets.any { it.set.isPerSide }
                        val hasNormalSets = selected.sets.any { !it.set.isPerSide }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("#", modifier = Modifier.width(24.dp), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                            if (hasSidedSets && !hasNormalSets) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                Text(
                                    stringResource(R.string.workout_col_reps),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    stringResource(
                                        if (selectedIsBodyWeight) {
                                            R.string.workout_col_added_weight_kg
                                        } else {
                                            R.string.workout_col_weight_kg
                                        },
                                    ),
                                    modifier = Modifier.weight(1.15f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Text(
                                stringResource(R.string.workout_col_rir),
                                modifier = Modifier.width(42.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.width(72.dp))
                        }
                        selected.sets.forEach { setData ->
                            WorkoutSetRow(
                                setData = setData,
                                drafts = drafts,
                                isActive = setData.set.id == activeSet?.set?.id,
                                isBodyWeight = selectedIsBodyWeight,
                                defaultTargetRir = state.defaultTargetRir,
                                onDraftChange = { drafts[setData.set.id] = it },
                                onOpenOptions = { showSetOptionsId = setData.set.id },
                                onOpenRir = { showRirEditId = setData.set.id },
                                onComplete = {
                                    val draft = drafts[setData.set.id] ?: defaultWorkoutDraft(setData, state.defaultTargetRir)
                                    if (setData.log?.completed == true) {
                                        feedback(UiSound.CLICK)
                                        viewModel.uncompleteSet(
                                            setId = setData.set.id,
                                            weightKg = draft.weightKg,
                                            reps = draft.reps,
                                            rir = draft.rir,
                                            notes = draft.notes,
                                            repsRight = draft.repsRight,
                                        )
                                    } else {
                                        feedback(UiSound.COMPLETE)
                                        viewModel.completeSet(
                                            setId = setData.set.id,
                                            weightKg = draft.weightKg,
                                            reps = draft.reps,
                                            rir = draft.rir,
                                            restSec = setData.set.restSec ?: selected.exercise.restSec,
                                            notes = draft.notes,
                                            repsRight = draft.repsRight,
                                        )
                                    }
                                },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (selected.exercise.restSec > 0) {
                                    Text(
                                        text = stringResource(R.string.session_rest_summary, selected.exercise.restSec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary,
                                        modifier = Modifier.padding(start = 4.dp),
                                    )
                                    IconButton(
                                        onClick = {
                                            feedback(UiSound.START)
                                            viewModel.startRestNow()
                                        },
                                        enabled = !state.restRunning,
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Timer,
                                            contentDescription = stringResource(R.string.workout_start_rest),
                                            tint = if (state.restRunning) colors.textTertiary else colors.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            feedback(UiSound.SELECTION)
                                            showExerciseTimerDialog = true
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = stringResource(R.string.session_rest_specific_title),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(R.string.session_rest_no_timer),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textTertiary,
                                        modifier = Modifier.padding(start = 4.dp),
                                    )
                                }
                            }
                            TextButton(onClick = { viewModel.addExtraSet(selected.exercise.id) }) {
                                Text(stringResource(R.string.session_add_set))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        // Barra inferior fija
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.pageBg)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (selected != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedIndex > 0) {
                        CircularIconButton(
                            icon = Icons.Outlined.ChevronLeft,
                            contentDescription = stringResource(R.string.workout_prev_exercise),
                            onClick = viewModel::previousExercise,
                        )
                    } else {
                        Spacer(Modifier.size(44.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    val primaryLabel = when {
                        activeSet != null -> stringResource(R.string.workout_set_done_button)
                        selectedIndex in 0 until exercises.lastIndex -> stringResource(R.string.workout_next_exercise)
                        else -> stringResource(R.string.workout_finish)
                    }
                    PillButton(
                        text = primaryLabel,
                        onClick = {
                            val setToComplete = activeSet
                            if (setToComplete != null) {
                                feedback(UiSound.COMPLETE)
                                val draft = drafts[setToComplete.set.id] ?: defaultWorkoutDraft(setToComplete, state.defaultTargetRir)
                                viewModel.completeSet(
                                    setId = setToComplete.set.id,
                                    weightKg = draft.weightKg,
                                    reps = draft.reps,
                                    rir = draft.rir,
                                    restSec = setToComplete.set.restSec ?: selected.exercise.restSec,
                                    notes = draft.notes,
                                    repsRight = draft.repsRight,
                                )
                            } else if (selectedIndex in 0 until exercises.lastIndex) {
                                viewModel.nextExercise()
                            } else {
                                showFinishConfirm = true
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    if (selectedIndex in 0 until exercises.lastIndex) {
                        CircularIconButton(
                            icon = Icons.Outlined.ChevronRight,
                            contentDescription = stringResource(R.string.workout_next_exercise),
                            onClick = viewModel::nextExercise,
                        )
                    } else {
                        Spacer(Modifier.size(44.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { pickerMode = PickerMode.Add }) {
                    Text(stringResource(R.string.workout_add_exercise_short))
                }
                TextButton(onClick = { showExerciseSheet = true }) {
                    Text(stringResource(R.string.workout_exercise_list))
                }
                TextButton(onClick = { showFinishConfirm = true }) {
                    Text(stringResource(R.string.workout_finish_short))
                }
            }
        }
    }

    if (showExerciseSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showExerciseSheet = false },
            sheetState = sheetState,
            containerColor = colors.bgRaised,
        ) {
            SessionListSheet(
                detail = detail,
                selectedExerciseId = selected?.exercise?.id,
                elapsedSec = state.elapsedSec,
                exerciseInfo = state.exerciseInfo,
                comparison = state.comparison,
                lang = lang,
                onSelect = { id ->
                    viewModel.selectExercise(id)
                    showExerciseSheet = false
                },
                onMove = viewModel::moveExercise,
                onRemove = { id ->
                    viewModel.removeExercise(id)
                    if (detail.exercises.size <= 1) showExerciseSheet = false
                },
                onToggleLight = viewModel::toggleLightSession,
                onCompare = { showComparison = true },
                onAddExercise = {
                    showExerciseSheet = false
                    pickerMode = PickerMode.Add
                },
                onAddCardio = {
                    showExerciseSheet = false
                    showCardioDialog = true
                },
                onFinish = {
                    showExerciseSheet = false
                    showFinishConfirm = true
                },
                onDiscard = {
                    showExerciseSheet = false
                    showDiscardConfirm = true
                },
            )
        }
    }

    val optionsSetData = showSetOptionsId?.let { id ->
        detail.exercises.flatMap { ex -> ex.sets.map { ex to it } }.firstOrNull { it.second.set.id == id }
    }
    if (optionsSetData != null) {
        val (exerciseData, setData) = optionsSetData
        val draft = drafts[setData.set.id]
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSetOptionsId = null },
            sheetState = sheetState,
            containerColor = colors.bgRaised,
        ) {
            SetOptionsSheet(
                setData = setData,
                defaultRestSec = exerciseData.exercise.restSec,
                defaultTargetRir = state.defaultTargetRir,
                draft = draft,
                onSave = { type, rest, rir, notes, completed ->
                    val baseDraft = draft ?: defaultWorkoutDraft(setData, state.defaultTargetRir)
                    drafts[setData.set.id] = baseDraft.copy(rir = rir, notes = notes)
                    viewModel.updateSetOptions(
                        setId = setData.set.id,
                        setType = type,
                        restSec = rest,
                        rir = rir,
                        notes = notes,
                        weightKg = baseDraft.weightKg,
                        reps = baseDraft.reps,
                        repsRight = baseDraft.repsRight,
                    )
                    showSetOptionsId = null
                },
                onDelete = {
                    viewModel.deleteSet(setData.set.id)
                    showSetOptionsId = null
                },
                onDismiss = { showSetOptionsId = null },
            )
        }
    }

    val rirSetData = showRirEditId?.let { id ->
        detail.exercises.flatMap { it.sets }.firstOrNull { it.set.id == id }
    }
    if (rirSetData != null) {
        val current = drafts[rirSetData.set.id] ?: defaultWorkoutDraft(rirSetData, state.defaultTargetRir)
        RirEditDialog(
            initial = current.rir ?: rirSetData.set.targetRir ?: state.defaultTargetRir,
            onDismiss = { showRirEditId = null },
            onConfirm = { value ->
                val base = drafts[rirSetData.set.id] ?: defaultWorkoutDraft(rirSetData, state.defaultTargetRir)
                drafts[rirSetData.set.id] = base.copy(rir = value)
                if (rirSetData.log != null) viewModel.updateSetRir(rirSetData.set.id, value)
                showRirEditId = null
            },
        )
    }

    pickerMode?.let { mode ->
        ExercisePickerDialog(
            mode = mode,
            query = pickerQuery,
            onQueryChange = { pickerQuery = it },
            choices = state.exerciseChoices,
            loading = state.exerciseSearchLoading,
            onPick = { choice ->
                when (mode) {
                    PickerMode.Add -> viewModel.addExercise(choice.id)
                    is PickerMode.Swap -> viewModel.swapExercise(mode.sessionExerciseId, choice.id)
                }
                pickerMode = null
            },
            onDismiss = { pickerMode = null },
        )
    }

    if (showComparison) {
        val comparison = state.comparison
        if (comparison?.previousKg != null) {
            ComparisonDialog(
                comparison = comparison,
                locale = locale,
                onDismiss = { showComparison = false },
            )
        } else {
            showComparison = false
        }
    }

    if (showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            modifier = Modifier.width(280.dp),
            title = { Text(stringResource(R.string.workout_finish_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.workout_finish_message))
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            showFinishConfirm = false
                            viewModel.discardSession(onDone)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.danger),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.danger,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.workout_finish_without_saving),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showFinishConfirm = false }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    TextButton(
                        onClick = {
                            showFinishConfirm = false
                            viewModel.finishSession(onDone)
                        },
                    ) {
                        Text(stringResource(R.string.workout_finish))
                    }
                }
            },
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
    if (showExerciseTimerDialog && selected != null) {
        ExerciseTimerDialog(
            title = stringResource(R.string.session_rest_specific_title),
            currentRestSec = selected.exercise.restSec,
            baseRestSec = state.defaultRestSec,
            onDismiss = { showExerciseTimerDialog = false },
            onConfirm = { seconds ->
                viewModel.updateExerciseRest(
                    sessionExerciseId = selected.exercise.id,
                    exerciseId = selected.exercise.exerciseId,
                    seconds = seconds,
                )
                showExerciseTimerDialog = false
            },
        )
    }
}

@Composable
private fun WorkoutSetRow(
    setData: SessionSetData,
    drafts: Map<String, WorkoutSetDraft>,
    isActive: Boolean,
    isBodyWeight: Boolean,
    defaultTargetRir: Int,
    onDraftChange: (WorkoutSetDraft) -> Unit,
    onOpenOptions: () -> Unit,
    onOpenRir: () -> Unit,
    onComplete: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val draft = drafts[setData.set.id] ?: defaultWorkoutDraft(setData, defaultTargetRir)
    val set = setData.set
    val completed = setData.log?.completed == true
    val rowBg = when {
        completed -> colors.sageSoft
        isActive -> colors.accentSoft
        else -> Color.Transparent
    }
    val typeLabel = setTypeLabel(set.setType)
    val leftReps = draft.reps ?: set.repMin
    val rightReps = draft.repsRight ?: leftReps
    val decrementWeight = {
        val next = ((draft.weightKg ?: 0.0) - 2.5).coerceAtLeast(0.0)
        onDraftChange(draft.copy(weightKg = next, repsRight = if (set.isPerSide) rightReps else draft.repsRight))
    }
    val incrementWeight = {
        val next = (draft.weightKg ?: 0.0) + 2.5
        onDraftChange(draft.copy(weightKg = next, repsRight = if (set.isPerSide) rightReps else draft.repsRight))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.width(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${set.setIndex + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                )
                if (set.isPerSide) {
                    Text("L/R", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                }
            }
            if (set.isPerSide) {
                Spacer(Modifier.weight(1f))
            } else {
                StepStepper(
                    value = leftReps.toString(),
                    onMinus = { onDraftChange(draft.copy(reps = max(1, leftReps - 1))) },
                    onPlus = { onDraftChange(draft.copy(reps = leftReps + 1)) },
                    modifier = Modifier.weight(1f),
                )
                StepStepper(
                    value = formatWeight(draft.weightKg ?: 0.0),
                    onMinus = decrementWeight,
                    onPlus = incrementWeight,
                    modifier = Modifier.weight(1.15f),
                )
            }
            RirCell(value = draft.rir, onClick = onOpenRir)
            IconButton(onClick = onOpenOptions, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Outlined.MoreHoriz,
                    contentDescription = stringResource(R.string.workout_set_options),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            CircularIconButton(
                icon = if (completed) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = stringResource(R.string.workout_complete_set),
                onClick = onComplete,
                filled = completed,
                modifier = Modifier.size(40.dp),
            )
        }
        if (set.isPerSide) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SetStepperLabel(stringResource(R.string.workout_reps_left_short))
                    StepStepper(
                        value = leftReps.toString(),
                        onMinus = {
                            onDraftChange(draft.copy(reps = max(1, leftReps - 1), repsRight = rightReps))
                        },
                        onPlus = {
                            onDraftChange(draft.copy(reps = leftReps + 1, repsRight = rightReps))
                        },
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    SetStepperLabel(stringResource(R.string.workout_reps_right_short))
                    StepStepper(
                        value = rightReps.toString(),
                        onMinus = {
                            onDraftChange(draft.copy(reps = leftReps, repsRight = max(1, rightReps - 1)))
                        },
                        onPlus = {
                            onDraftChange(draft.copy(reps = leftReps, repsRight = rightReps + 1))
                        },
                    )
                }
                Column(modifier = Modifier.weight(1.15f)) {
                    SetStepperLabel(
                        stringResource(
                            if (isBodyWeight) R.string.workout_lastre else R.string.workout_col_weight,
                        ),
                    )
                    StepStepper(
                        value = formatWeight(draft.weightKg ?: 0.0),
                        onMinus = decrementWeight,
                        onPlus = incrementWeight,
                    )
                }
            }
        }
        if (set.setType != SetType.EFFECTIVE || !setData.log?.notes.isNullOrBlank()) {
            Row(
                modifier = Modifier.padding(start = 32.dp, end = 8.dp, top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(setTypeColor(set.setType)),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = buildString {
                        append(stringResource(typeLabel))
                        setData.log?.notes?.takeIf { it.isNotBlank() }?.let { note ->
                            append(" · ")
                            append(note)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SetStepperLabel(text: String) {
    val colors = LocalExtendedColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = colors.textTertiary,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    )
}

@Composable
private fun RirCell(
    value: Int?,
    onClick: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Box(
        modifier = Modifier
            .width(42.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.bgRaised2)
            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
            .feedbackClick(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = value?.toString() ?: "–",
            style = MaterialTheme.typography.titleSmall,
            color = if (value == null) colors.textTertiary else colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RirEditDialog(
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var value by remember(initial) { mutableStateOf(initial.coerceIn(0, 10)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_set_rir_title)) },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepButton(text = "−", onClick = { value = (value - 1).coerceAtLeast(0) })
                Text(
                    text = if (value == 0) stringResource(R.string.workout_rir_failure) else value.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                StepButton(text = "+", onClick = { value = (value + 1).coerceAtMost(10) })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) {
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

@Composable
private fun StepStepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = modifier.padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        StepButton(text = "−", onClick = onMinus)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        StepButton(text = "+", onClick = onPlus)
    }
}

@Composable
private fun StepButton(text: String, onClick: () -> Unit) {
    val colors = LocalExtendedColors.current
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.bgRaised2)
            .feedbackClick(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
    }
}

@Composable
private fun RestTimerCard(
    remainingSec: Int,
    totalSec: Int,
    completedSets: Int,
    totalSets: Int,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val total = max(1, totalSec)
    val elapsed = (total - remainingSec).coerceIn(0, total)
    val fraction = elapsed.toFloat() / total.toFloat()
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val segments = 30
                repeat(segments) { index ->
                    val active = (index + 0.5f) / segments <= fraction
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(20.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) colors.sage else colors.bgRaised2),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.workout_resting),
                style = MaterialTheme.typography.labelSmall,
                color = colors.sage,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(horizontalAlignment = Alignment.Start, modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatElapsed(elapsed.toLong()),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.workout_rest_elapsed),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1.3f)) {
                    Text(
                        text = formatElapsed(remainingSec.toLong()),
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.workout_rest_tap_change),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.sage,
                    )
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.workout_sets_done, completedSets, totalSets),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.workout_sets_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onAdjust(-15) }) { Text("-15 s") }
                TextButton(onClick = onSkip) { Text(stringResource(R.string.workout_rest_skip)) }
                TextButton(onClick = { onAdjust(15) }) { Text("+15 s") }
            }
        }
    }
}

@Composable
private fun SessionListSheet(
    detail: eus.christian.myapplication.domain.model.SessionDetail,
    selectedExerciseId: String?,
    elapsedSec: Long,
    exerciseInfo: Map<String, ExerciseChoice>,
    comparison: SessionVolumeComparison?,
    lang: String,
    onSelect: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onToggleLight: () -> Unit,
    onCompare: () -> Unit,
    onAddExercise: () -> Unit,
    onAddCardio: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.workout_session_sheet_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(
                R.string.workout_session_sheet_subtitle,
                detail.exercises.size,
                formatElapsed(elapsedSec),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        detail.exercises.forEachIndexed { index, item ->
            val completed = item.sets.isNotEmpty() && item.sets.all { it.log?.completed == true }
            val isSelected = item.exercise.id == selectedExerciseId
            val info = exerciseInfo[item.exercise.exerciseId]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) colors.bgRaised else Color.Transparent)
                    .border(
                        width = if (isSelected) 1.dp else 0.dp,
                        color = if (isSelected) colors.textSecondary else Color.Transparent,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .feedbackClick { onSelect(item.exercise.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (completed) colors.sage else colors.bgRaised2),
                    contentAlignment = Alignment.Center,
                ) {
                    if (completed) {
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.workout_exercise_done), tint = colors.onEmber, modifier = Modifier.size(20.dp))
                    } else {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                ExerciseThumbnail(
                    imageAsset = info?.imageAsset.orEmpty(),
                    modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val doneSets = item.sets.count { it.log?.completed == true }
                    val subtitle = buildString {
                        append(stringResource(R.string.workout_sets_of, doneSets, item.sets.size))
                        if (isSelected && !completed) {
                            append(" · ")
                            append(stringResource(R.string.workout_now))
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (completed) colors.sage else colors.textSecondary,
                        maxLines = 1,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { onMove(item.exercise.id, -1) },
                        enabled = index > 0,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(Icons.Outlined.ArrowUpward, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onMove(item.exercise.id, 1) },
                        enabled = index < detail.exercises.lastIndex,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(Icons.Outlined.ArrowDownward, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
                IconButton(
                    onClick = { onRemove(item.exercise.id) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.workout_remove_exercise), tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.workout_reorder_hint),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 4.dp) {
            ToggleSettingRow(
                title = stringResource(R.string.workout_light_session),
                subtitle = stringResource(R.string.workout_light_session_body),
                checked = detail.session.isLight,
                onCheckedChange = { _ -> onToggleLight() },
            )
        }
        if (comparison?.previousKg != null) {
            Spacer(Modifier.height(8.dp))
            EmberCard(modifier = Modifier.fillMaxWidth(), onClick = onCompare, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.workout_comparison_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                        )
                        val delta = volumeDeltaPercent(comparison.currentKg, comparison.previousKg)
                        Text(
                            text = stringResource(R.string.workout_comparison_cta) + " · " + (if (delta >= 0) "+" else "") + "${delta.roundToInt()} %",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (delta >= 0) colors.sage else colors.warn,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(
            text = stringResource(R.string.workout_add_exercise_short),
            onClick = onAddExercise,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = onAddCardio) { Text(stringResource(R.string.session_add_cardio)) }
            TextButton(onClick = onFinish) { Text(stringResource(R.string.workout_finish_short)) }
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.workout_discard), color = colors.danger)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.workout_finish_message),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SetOptionsSheet(
    setData: SessionSetData,
    defaultRestSec: Int,
    defaultTargetRir: Int,
    draft: WorkoutSetDraft?,
    onSave: (SetType, Int?, Int?, String?, Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val set = setData.set
    val log = setData.log
    var selectedType by remember(set.id) { mutableStateOf(set.setType) }
    var restSec by remember(set.id) { mutableStateOf((set.restSec ?: defaultRestSec).coerceAtLeast(0)) }
    var rir by remember(set.id) {
        mutableStateOf((draft?.rir ?: log?.rir ?: set.targetRir ?: defaultTargetRir).coerceIn(0, 10))
    }
    var note by remember(set.id) { mutableStateOf(draft?.notes ?: log?.notes.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.workout_set_type_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(10.dp))
        SetType.entries.forEach { type ->
            val selected = type == selectedType
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) colors.bgRaised else Color.Transparent)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) colors.textPrimary else colors.border,
                        shape = RoundedCornerShape(16.dp),
                    )
                    .feedbackClick { selectedType = type }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(setTypeColor(type)),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(setTypeLabel(type)),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(setTypeDescription(type)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                if (selected) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.workout_set_rest_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.workout_set_rest_default, formatElapsed(restSec.toLong())),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                TextButton(onClick = { restSec = (restSec - 15).coerceAtLeast(0) }) { Text("-15") }
                TextButton(onClick = { restSec += 15 }) { Text("+15") }
            }
        }
        Spacer(Modifier.height(8.dp))
        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.workout_col_rir),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.width(44.dp),
                )
                TextButton(onClick = { rir = (rir - 1).coerceAtLeast(0) }) { Text("−") }
                Text(
                    text = if (rir == 0) stringResource(R.string.workout_rir_failure) else rir.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = { rir = (rir + 1).coerceAtMost(10) }) { Text("+") }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.workout_set_note_label),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.workout_set_note_hint)) },
            minLines = 2,
            maxLines = 4,
        )
        Spacer(Modifier.height(14.dp))
        PillButton(
            text = stringResource(R.string.workout_set_done),
            onClick = {
                onSave(
                    selectedType,
                    if (restSec == defaultRestSec) null else restSec,
                    rir,
                    note.trim().takeIf { it.isNotEmpty() },
                    log?.completed == true,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.workout_set_delete), color = colors.danger)
        }
        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.common_cancel))
        }
    }
}

@Composable
private fun ExercisePickerDialog(
    mode: PickerMode,
    query: String,
    onQueryChange: (String) -> Unit,
    choices: List<ExerciseChoice>,
    loading: Boolean,
    onPick: (ExerciseChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val title = when (mode) {
        PickerMode.Add -> stringResource(R.string.workout_add_exercise_title)
        is PickerMode.Swap -> stringResource(R.string.workout_swap_exercise_title)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgRaised,
        title = { Text(title, color = colors.textPrimary) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.workout_search_exercise)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                )
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                } else if (choices.isEmpty()) {
                    Text(
                        text = stringResource(R.string.workout_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                    ) {
                        items(choices, key = { it.id }) { choice ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .feedbackClick {
                                        onPick(choice)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ExerciseThumbnail(imageAsset = choice.imageAsset)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = choice.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = choice.target,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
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
private fun ComparisonDialog(
    comparison: SessionVolumeComparison,
    locale: Locale,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val previous = comparison.previousKg ?: 0.0
    val delta = volumeDeltaPercent(comparison.currentKg, previous)
    val heading = when {
        delta > 0.5 -> R.string.workout_comparison_ahead
        delta < -0.5 -> R.string.workout_comparison_behind
        else -> R.string.workout_comparison_same
    }
    val accentColor = when {
        delta > 0.5 -> colors.sage
        delta < -0.5 -> colors.warn
        else -> colors.textSecondary
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgRaised,
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.workout_comparison_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                comparison.previousDate?.let { date ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.workout_comparison_then) + " " +
                            date.format(DateTimeFormatter.ofPattern("d MMM", locale)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(heading),
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = (if (delta >= 0) "+" else "") + "${delta.roundToInt()} %",
                            style = MaterialTheme.typography.displayMedium,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.workout_comparison_today), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Text("${formatWeight(comparison.currentKg)} kg", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.workout_comparison_then), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Text("${formatWeight(previous)} kg", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.workout_comparison_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        },
        confirmButton = {
            PillButton(
                text = stringResource(R.string.workout_comparison_done),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

private fun volumeDeltaPercent(current: Double, previous: Double): Double =
    if (abs(previous) < 0.001) 0.0 else ((current - previous) / previous) * 100.0

private fun formatElapsed(totalSec: Long): String {
    val safe = totalSec.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}

private fun formatWeight(value: Double?): String {
    val v = value ?: 0.0
    return if (abs(v - v.roundToInt()) < 0.001) {
        v.roundToInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", v).trimEnd('0').trimEnd('.')
    }
}

private fun formatLastPerformance(
    last: List<LastPerformanceSet>,
    isBodyWeight: Boolean,
    bodyWeightKg: Double?,
): String =
    last.joinToString(" · ") { set ->
        val reps = if (set.repsRight != null) {
            "${set.reps ?: 0}/${set.repsRight}"
        } else {
            "${set.reps ?: 0}"
        }
        val weight = BodyWeightLoad.effectiveWeightKg(set.weightKg, bodyWeightKg, isBodyWeight)
        "${formatWeight(weight)}×$reps"
    }

@Composable
private fun nextTargetText(
    selected: SessionExerciseData,
    last: List<LastPerformanceSet>,
    isBodyWeight: Boolean,
    bodyWeightKg: Double?,
): String? {
    val working = selected.sets.filter { it.set.setType != SetType.WARMUP }
    val first = working.firstOrNull() ?: selected.sets.firstOrNull() ?: return null
    val weight = first.set.targetWeightKg
    val reps = working.take(4).joinToString("/") { (it.set.repMax).toString() }
    if (last.isEmpty()) {
        val base = buildString {
            if (weight != null) {
                val effectiveWeight = BodyWeightLoad.effectiveWeightKg(weight, bodyWeightKg, isBodyWeight)
                append("${formatWeight(effectiveWeight)} kg × ")
            }
            append(reps)
        }
        return base.takeIf { it.isNotBlank() }
    }
    val lastWeight = BodyWeightLoad.effectiveWeightKg(
        enteredWeightKg = last.maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0,
        bodyWeightKg = bodyWeightKg,
        isBodyWeight = isBodyWeight,
    )
    val lastTopReps = last.maxOfOrNull { it.reps ?: 0 } ?: 0
    return "${formatWeight(lastWeight)} kg × ${reps.ifBlank { (lastTopReps + 1).toString() }} · " +
        stringResource(R.string.workout_next_same_weight)
}

private fun setTypeLabel(type: SetType): Int = when (type) {
    SetType.EFFECTIVE -> R.string.workout_set_type_effective
    SetType.WARMUP -> R.string.workout_set_type_warmup
    SetType.DROP -> R.string.workout_set_type_drop
    SetType.FAILURE -> R.string.workout_set_type_failure
    SetType.REST_PAUSE -> R.string.workout_set_type_rest_pause
    SetType.CLUSTER -> R.string.workout_set_type_cluster
}

private fun setTypeDescription(type: SetType): Int = when (type) {
    SetType.EFFECTIVE -> R.string.workout_set_type_effective_desc
    SetType.WARMUP -> R.string.workout_set_type_warmup_desc
    SetType.DROP -> R.string.workout_set_type_drop_desc
    SetType.FAILURE -> R.string.workout_set_type_failure_desc
    SetType.REST_PAUSE -> R.string.workout_set_type_rest_pause_desc
    SetType.CLUSTER -> R.string.workout_set_type_cluster_desc
}

@Composable
private fun setTypeColor(type: SetType): Color {
    val colors = LocalExtendedColors.current
    return when (type) {
        SetType.EFFECTIVE -> colors.textPrimary
        SetType.WARMUP -> colors.warn
        SetType.DROP -> colors.info
        SetType.FAILURE -> colors.danger
        SetType.REST_PAUSE -> colors.brass
        SetType.CLUSTER -> colors.sage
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
