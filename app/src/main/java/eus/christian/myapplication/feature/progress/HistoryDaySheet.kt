package eus.christian.myapplication.feature.progress

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.engine.BodyWeightLoad
import eus.christian.myapplication.domain.model.SessionSetData
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.feature.common.ConfirmDialog
import eus.christian.myapplication.feature.exercises.ExerciseThumbnail
import eus.christian.myapplication.feature.plans.cardioTypeLabel
import eus.christian.myapplication.feature.plans.intensityLabel
import eus.christian.myapplication.feature.common.MuscleStimulusCard
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class HistorySetDraft(
    val weightKg: Double?,
    val reps: Int?,
    val rir: Int?,
    val completed: Boolean,
    val setType: SetType,
    val repsRight: Int? = null,
)

private enum class HistoryEditField { REPS, REPS_RIGHT, WEIGHT, RIR }

private data class HistoryValueEdit(
    val setId: String,
    val field: HistoryEditField,
    val initial: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryDaySheet(
    day: DayHistoryDetail,
    canRepeat: Boolean,
    canAddLooseSet: Boolean,
    canAddSession: Boolean,
    sessionOptions: List<HistorySessionOption>,
    sessionPickerVisible: Boolean,
    bodyWeightKg: Double?,
    defaultTargetRir: Int,
    exerciseRirOverrides: Map<String, Int>,
    gender: String,
    picker: HistoryExercisePickerState,
    locale: Locale,
    onDismiss: () -> Unit,
    onSaveExercise: (String, List<HistorySetEdit>, () -> Unit) -> Unit,
    onAddSet: (String) -> Unit,
    onDeleteSet: (String) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onRepeat: (String) -> Unit,
    onOpenLoosePicker: () -> Unit,
    onCloseLoosePicker: () -> Unit,
    onSearchLoosePicker: (String) -> Unit,
    onPickLooseExercise: (String) -> Unit,
    onOpenSessionPicker: () -> Unit,
    onCloseSessionPicker: () -> Unit,
    onPickSession: (String) -> Unit,
) {
    var editingExerciseId by remember(day.date) { mutableStateOf<String?>(null) }
    var deleteSessionTarget by remember(day.date) { mutableStateOf<DayHistorySession?>(null) }
    var expandedStimulusSessionId by remember(day.date) { mutableStateOf<String?>(null) }
    val editingExercise = editingExerciseId?.let { id ->
        day.sessions.flatMap { it.exercises }.firstOrNull { it.sessionExerciseId == id }
    }
    if (editingExercise != null) {
        ExerciseHistoryEditSheet(
            exercise = editingExercise,
            bodyWeightKg = bodyWeightKg,
            defaultTargetRir = exerciseRirOverrides[editingExercise.exerciseId] ?: defaultTargetRir,
            onSetChange = {},
            onDeleteSet = onDeleteSet,
            onAddSet = { onAddSet(editingExercise.sessionExerciseId) },
            onSave = { edits ->
                onSaveExercise(editingExercise.sessionExerciseId, edits) {
                    editingExerciseId = null
                }
            },
            onRemove = {
                onRemoveExercise(editingExercise.sessionExerciseId)
                editingExerciseId = null
            },
            onDismiss = { editingExerciseId = null },
        )
        return
    }

    val colors = LocalExtendedColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var resetDragJob by remember { mutableStateOf<Job?>(null) }
    val dismissThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
    val maxDragPx = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
    val dismissSheet: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) onDismiss()
        }
    }
    val resetDrag: () -> Unit = {
        if (dragOffsetPx > 0f) {
            resetDragJob = scope.launch {
                animate(
                    initialValue = dragOffsetPx,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) { value, _ -> dragOffsetPx = value }
            }
        }
    }
    val handleDragEnd: () -> Unit = {
        if (dragOffsetPx >= dismissThresholdPx) dismissSheet() else resetDrag()
    }
    val maxContentHeight = (LocalWindowInfo.current.containerDpSize.height * 0.85f - 36.dp)
        .coerceAtLeast(200.dp)
    ModalBottomSheet(
        modifier = Modifier.graphicsLayer { translationY = dragOffsetPx },
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = {
            HistorySheetHandle(
                onDragStart = {
                    resetDragJob?.cancel()
                    resetDragJob = null
                },
                onDrag = { delta ->
                    dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                },
                onDragEnd = handleDragEnd,
                onDragCancel = resetDrag,
            )
        },
        containerColor = colors.bgRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            val title = day.date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", locale))
                .replaceFirstChar { it.uppercase(locale) }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HistoryStat(
                    label = stringResource(R.string.history_day_exercises),
                    value = day.exerciseCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                HistoryStat(
                    label = stringResource(R.string.history_day_sets),
                    value = day.setsCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                HistoryStat(
                    label = stringResource(R.string.history_day_volume),
                    value = formatVolume(day.volumeKg),
                    modifier = Modifier.weight(1f),
                )
                HistoryStat(
                    label = stringResource(R.string.history_day_time),
                    value = "${day.durationMinutes}m",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.history_day_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            if (day.sessions.isEmpty()) {
                Text(
                    text = stringResource(R.string.history_day_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                day.sessions.forEach { session ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = session.session.sessionName,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                expandedStimulusSessionId = if (expandedStimulusSessionId == session.session.id) {
                                    null
                                } else {
                                    session.session.id
                                }
                            },
                        ) {
                            Text(
                                stringResource(
                                    if (expandedStimulusSessionId == session.session.id) {
                                        R.string.hide_muscle_map
                                    } else {
                                        R.string.show_muscle_map
                                    },
                                ),
                            )
                        }
                        IconButton(
                            onClick = { deleteSessionTarget = session },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.history_delete_session),
                                tint = colors.danger,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (expandedStimulusSessionId == session.session.id) {
                        EmberCard(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = 10.dp) {
                            Column {
                                Text(
                                    text = stringResource(R.string.muscle_stimulus_sessions_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Spacer(Modifier.height(6.dp))
                                MuscleStimulusCard(
                                    values = session.stimulusByMuscle,
                                    gender = gender,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    session.exercises.forEachIndexed { index, exercise ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                thickness = 1.dp,
                                color = colors.border,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .feedbackClick { editingExerciseId = exercise.sessionExerciseId }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentSoft)
                                        .border(1.dp, colors.accent.copy(alpha = 0.5f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = (index + 1).toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = exercise.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = setSummary(exercise.sets, exercise.isBodyWeight, bodyWeightKg),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 34.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (day.cardioLogs.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.history_cardio_section),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    day.cardioLogs.forEach { log ->
                        EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                            Column {
                                val time = log.performedAt
                                    .atZone(ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("HH:mm", locale))
                                Text(
                                    text = "$time · ${stringResource(cardioTypeLabel(log.type))}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                val details = buildList {
                                    add("${log.durationSec / 60} min")
                                    log.distanceKm?.let { add("$it km") }
                                    log.avgHeartRateBpm?.let { add("$it lpm") }
                                    add(stringResource(intensityLabel(log.intensity)))
                                }.joinToString(" · ")
                                Text(
                                    text = details,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                                log.notes?.takeIf { it.isNotBlank() }?.let { note ->
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textTertiary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (canAddSession) {
                Spacer(Modifier.height(8.dp))
                PillButton(
                    text = stringResource(R.string.history_add_session),
                    onClick = onOpenSessionPicker,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (canAddLooseSet) {
                Spacer(Modifier.height(8.dp))
                PillButton(
                    text = stringResource(R.string.history_add_loose_set),
                    onClick = onOpenLoosePicker,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (canRepeat && day.sessions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                PillButton(
                    text = stringResource(R.string.history_repeat_session),
                    onClick = { onRepeat(day.sessions.last().session.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (picker.visible) {
        HistoryLooseExercisePickerDialog(
            picker = picker,
            onQueryChange = onSearchLoosePicker,
            onPick = onPickLooseExercise,
            onDismiss = onCloseLoosePicker,
        )
    }
    if (sessionPickerVisible) {
        HistorySessionPickerDialog(
            options = sessionOptions,
            onPick = onPickSession,
            onDismiss = onCloseSessionPicker,
        )
    }
    deleteSessionTarget?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.history_delete_session_title),
            message = stringResource(
                R.string.history_delete_session_message,
                target.session.sessionName,
            ),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { onDeleteSession(target.session.id) },
            onDismiss = { deleteSessionTarget = null },
        )
    }
}

@Composable
private fun HistorySheetHandle(
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { onDragStart() },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        onDrag(dragAmount)
                    },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragCancel() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.textTertiary),
        )
    }
}

@Composable
private fun HistorySessionPickerDialog(
    options: List<HistorySessionOption>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgRaised,
        title = {
            Text(
                text = stringResource(R.string.history_session_picker_title),
                color = colors.textPrimary,
            )
        },
        text = {
            if (options.isEmpty()) {
                Text(
                    text = stringResource(R.string.history_session_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEach { option ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .feedbackClick { onPick(option.planSessionId) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            Text(
                                text = option.sessionName,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = option.planName,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
private fun HistoryLooseExercisePickerDialog(
    picker: HistoryExercisePickerState,
    onQueryChange: (String) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgRaised,
        title = {
            Text(
                text = stringResource(R.string.history_loose_picker_title),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = picker.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.workout_search_exercise)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                )
                Spacer(Modifier.height(8.dp))
                if (picker.loading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                } else if (picker.rows.isEmpty()) {
                    Text(
                        text = stringResource(R.string.workout_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        picker.rows.forEach { choice ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .feedbackClick { onPick(choice.id) }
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
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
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

@Composable
private fun HistoryStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseHistoryEditSheet(
    exercise: DayHistoryExercise,
    bodyWeightKg: Double?,
    defaultTargetRir: Int,
    onSetChange: () -> Unit,
    onDeleteSet: (String) -> Unit,
    onAddSet: () -> Unit,
    onSave: (List<HistorySetEdit>) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val drafts = remember(exercise.sessionExerciseId) { mutableStateMapOf<String, HistorySetDraft>() }
    var typeMenuSetId by remember(exercise.sessionExerciseId) { mutableStateOf<String?>(null) }
    var editTarget by remember(exercise.sessionExerciseId) { mutableStateOf<HistoryValueEdit?>(null) }
    LaunchedEffect(exercise.sets) {
        exercise.sets.forEach { setData ->
            if (setData.set.id !in drafts) {
                drafts[setData.set.id] = defaultHistoryDraft(setData)
            }
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var resetDragJob by remember { mutableStateOf<Job?>(null) }
    val dismissThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
    val maxDragPx = LocalWindowInfo.current.containerSize.height.toFloat().coerceAtLeast(1f)
    val dismissSheet: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) onDismiss()
        }
    }
    val resetDrag: () -> Unit = {
        if (dragOffsetPx > 0f) {
            resetDragJob = scope.launch {
                animate(
                    initialValue = dragOffsetPx,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) { value, _ -> dragOffsetPx = value }
            }
        }
    }
    val handleDragEnd: () -> Unit = {
        if (dragOffsetPx >= dismissThresholdPx) dismissSheet() else resetDrag()
    }
    val maxContentHeight = (LocalWindowInfo.current.containerDpSize.height * 0.85f - 36.dp)
        .coerceAtLeast(200.dp)
    ModalBottomSheet(
        modifier = Modifier.graphicsLayer { translationY = dragOffsetPx },
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = {
            HistorySheetHandle(
                onDragStart = {
                    resetDragJob?.cancel()
                    resetDragJob = null
                },
                onDrag = { delta ->
                    dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                },
                onDragEnd = handleDragEnd,
                onDragCancel = resetDrag,
            )
        },
        containerColor = colors.bgRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = exercise.displayName,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.history_day_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            if (exercise.isBodyWeight) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = bodyWeightKg?.let {
                        stringResource(R.string.workout_bodyweight_base_hint, formatWeight(it))
                    } ?: stringResource(R.string.workout_bodyweight_no_base_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(12.dp))
            exercise.sets.forEach { setData ->
                val draft = drafts[setData.set.id] ?: defaultHistoryDraft(setData)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.bgRaised2)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.bgRaised)
                                    .feedbackClick { typeMenuSetId = setData.set.id }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = (setData.set.setIndex + 1).toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = historySetTypeColor(draft.setType),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(historySetTypeLabel(draft.setType)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = historySetTypeColor(draft.setType),
                                )
                            }
                            DropdownMenu(
                                expanded = typeMenuSetId == setData.set.id,
                                onDismissRequest = { typeMenuSetId = null },
                            ) {
                                SetType.entries.forEach { type ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(historySetTypeLabel(type)),
                                                color = historySetTypeColor(type),
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        },
                                        onClick = {
                                            drafts[setData.set.id] = draft.copy(setType = type)
                                            typeMenuSetId = null
                                            onSetChange()
                                        },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(if (draft.completed) colors.sageSoft else colors.mutedFill)
                                .border(
                                    width = 1.dp,
                                    color = if (draft.completed) colors.sage else colors.border,
                                    shape = RoundedCornerShape(100.dp),
                                )
                                .feedbackClick {
                                    drafts[setData.set.id] = draft.copy(completed = !draft.completed)
                                    onSetChange()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (draft.completed) R.string.history_set_completed else R.string.history_set_not_completed,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draft.completed) colors.sage else colors.textTertiary,
                            )
                        }
                        IconButton(
                            onClick = {
                                drafts.remove(setData.set.id)
                                onDeleteSet(setData.set.id)
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.common_delete),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val leftReps = draft.reps ?: setData.set.repMin
                    val rightReps = draft.repsRight ?: leftReps
                    val weightEditor: @Composable () -> Unit = {
                        Column(modifier = Modifier.weight(1.1f)) {
                            HistoryFieldLabel(
                                stringResource(
                                    if (exercise.isBodyWeight) {
                                        R.string.workout_col_added_weight_kg
                                    } else {
                                        R.string.workout_col_weight_kg
                                    },
                                ),
                            )
                            HistoryStepStepper(
                                value = formatWeight(draft.weightKg ?: 0.0),
                                onMinus = {
                                    drafts[setData.set.id] = draft.copy(
                                        weightKg = ((draft.weightKg ?: 0.0) - 2.5).coerceAtLeast(0.0),
                                        repsRight = if (setData.set.isPerSide) rightReps else draft.repsRight,
                                    )
                                    onSetChange()
                                },
                                onPlus = {
                                    drafts[setData.set.id] = draft.copy(
                                        weightKg = (draft.weightKg ?: 0.0) + 2.5,
                                        repsRight = if (setData.set.isPerSide) rightReps else draft.repsRight,
                                    )
                                    onSetChange()
                                },
                                onEdit = {
                                    editTarget = HistoryValueEdit(
                                        setId = setData.set.id,
                                        field = HistoryEditField.WEIGHT,
                                        initial = formatWeight(draft.weightKg ?: 0.0),
                                    )
                                },
                            )
                        }
                    }
                    val rirEditor: @Composable () -> Unit = {
                        Column(modifier = Modifier.weight(0.85f)) {
                            HistoryFieldLabel(stringResource(R.string.history_rir_label))
                            val rir = draft.rir ?: setData.set.targetRir ?: defaultTargetRir
                            HistoryStepStepper(
                                value = rir.toString(),
                                onMinus = {
                                    drafts[setData.set.id] = draft.copy(
                                        rir = ((draft.rir ?: setData.set.targetRir ?: defaultTargetRir) - 1).coerceAtLeast(0),
                                    )
                                    onSetChange()
                                },
                                onPlus = {
                                    drafts[setData.set.id] = draft.copy(
                                        rir = ((draft.rir ?: setData.set.targetRir ?: defaultTargetRir) + 1).coerceAtMost(10),
                                    )
                                    onSetChange()
                                },
                                onEdit = {
                                    editTarget = HistoryValueEdit(
                                        setId = setData.set.id,
                                        field = HistoryEditField.RIR,
                                        initial = rir.toString(),
                                    )
                                },
                            )
                        }
                    }
                    val leftRepsEditor: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier = modifier) {
                            HistoryFieldLabel(stringResource(R.string.workout_reps_left_short))
                            HistoryStepStepper(
                                value = leftReps.toString(),
                                onMinus = {
                                    drafts[setData.set.id] = draft.copy(
                                        reps = (leftReps - 1).coerceAtLeast(1),
                                        repsRight = if (setData.set.isPerSide) rightReps else draft.repsRight,
                                    )
                                    onSetChange()
                                },
                                onPlus = {
                                    drafts[setData.set.id] = draft.copy(
                                        reps = (leftReps + 1).coerceAtMost(1000),
                                        repsRight = if (setData.set.isPerSide) rightReps else draft.repsRight,
                                    )
                                    onSetChange()
                                },
                                onEdit = {
                                    editTarget = HistoryValueEdit(
                                        setId = setData.set.id,
                                        field = HistoryEditField.REPS,
                                        initial = leftReps.toString(),
                                    )
                                },
                            )
                        }
                    }
                    val rightRepsEditor: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier = modifier) {
                            HistoryFieldLabel(stringResource(R.string.workout_reps_right_short))
                            HistoryStepStepper(
                                value = rightReps.toString(),
                                onMinus = {
                                    drafts[setData.set.id] = draft.copy(
                                        reps = leftReps,
                                        repsRight = (rightReps - 1).coerceAtLeast(1),
                                    )
                                    onSetChange()
                                },
                                onPlus = {
                                    drafts[setData.set.id] = draft.copy(
                                        reps = leftReps,
                                        repsRight = (rightReps + 1).coerceAtMost(1000),
                                    )
                                    onSetChange()
                                },
                                onEdit = {
                                    editTarget = HistoryValueEdit(
                                        setId = setData.set.id,
                                        field = HistoryEditField.REPS_RIGHT,
                                        initial = rightReps.toString(),
                                    )
                                },
                            )
                        }
                    }
                    if (setData.set.isPerSide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            leftRepsEditor(Modifier.weight(1f))
                            rightRepsEditor(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            weightEditor()
                            rirEditor()
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                HistoryFieldLabel(stringResource(R.string.workout_col_reps))
                                HistoryStepStepper(
                                    value = leftReps.toString(),
                                    onMinus = {
                                        drafts[setData.set.id] = draft.copy(
                                            reps = (leftReps - 1).coerceAtLeast(1),
                                        )
                                        onSetChange()
                                    },
                                    onPlus = {
                                        drafts[setData.set.id] = draft.copy(
                                            reps = (leftReps + 1).coerceAtMost(1000),
                                        )
                                        onSetChange()
                                    },
                                    onEdit = {
                                        editTarget = HistoryValueEdit(
                                            setId = setData.set.id,
                                            field = HistoryEditField.REPS,
                                            initial = leftReps.toString(),
                                        )
                                    },
                                )
                            }
                            weightEditor()
                            rirEditor()
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onAddSet,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
            ) {
                Text("+ " + stringResource(R.string.session_add_set).uppercase(Locale.ROOT))
            }
            Spacer(Modifier.height(14.dp))
            PillButton(
                text = stringResource(R.string.workout_set_done),
                onClick = {
                    val edits = exercise.sets.mapNotNull { setData ->
                        val draft = drafts[setData.set.id] ?: return@mapNotNull null
                        HistorySetEdit(
                            setId = setData.set.id,
                            weightKg = draft.weightKg,
                            reps = draft.reps,
                            rir = draft.rir,
                            completed = draft.completed,
                            setType = draft.setType,
                            restSec = setData.set.restSec,
                            repsRight = draft.repsRight,
                        )
                    }
                    onSave(edits)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onRemove,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = colors.danger,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.workout_remove_exercise), color = colors.danger)
            }
        }
    }
    editTarget?.let { target ->
        HistoryValueDialog(
            edit = target,
            weightTitle = if (exercise.isBodyWeight) {
                R.string.history_edit_added_weight_title
            } else {
                R.string.history_edit_weight_title
            },
            onDismiss = { editTarget = null },
            onConfirm = { raw ->
                val current = drafts[target.setId]
                if (current != null) {
                    when (target.field) {
                        HistoryEditField.REPS -> {
                            val parsed = raw.trim().toIntOrNull()
                            if (parsed != null) {
                                drafts[target.setId] = current.copy(reps = parsed.coerceIn(1, 1000))
                                onSetChange()
                                editTarget = null
                            }
                        }
                        HistoryEditField.REPS_RIGHT -> {
                            val parsed = raw.trim().toIntOrNull()
                            if (parsed != null) {
                                drafts[target.setId] = current.copy(repsRight = parsed.coerceIn(1, 1000))
                                onSetChange()
                                editTarget = null
                            }
                        }
                        HistoryEditField.WEIGHT -> {
                            val parsed = raw.trim().replace(',', '.').toDoubleOrNull()
                            if (parsed != null) {
                                drafts[target.setId] = current.copy(weightKg = parsed.coerceAtLeast(0.0))
                                onSetChange()
                                editTarget = null
                            }
                        }
                        HistoryEditField.RIR -> {
                            val parsed = raw.trim().toIntOrNull()
                            if (parsed != null) {
                                drafts[target.setId] = current.copy(rir = parsed.coerceIn(0, 10))
                                onSetChange()
                                editTarget = null
                            }
                        }
                    }
                } else {
                    editTarget = null
                }
            },
        )
    }
}

private fun defaultHistoryDraft(setData: SessionSetData): HistorySetDraft {
    val reps = setData.log?.reps ?: setData.set.repMin
    return HistorySetDraft(
        weightKg = setData.log?.weightKg ?: setData.set.targetWeightKg,
        reps = reps,
        rir = setData.log?.rir ?: setData.set.targetRir,
        completed = setData.log?.completed == true,
        setType = setData.set.setType,
        repsRight = if (setData.set.isPerSide) setData.log?.repsRight ?: reps else null,
    )
}

@Composable
private fun HistoryFieldLabel(label: String) {
    val colors = LocalExtendedColors.current
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = colors.textTertiary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(4.dp))
}

private fun historySetTypeLabel(type: SetType): Int = when (type) {
    SetType.EFFECTIVE -> R.string.workout_set_type_effective
    SetType.WARMUP -> R.string.workout_set_type_warmup
    SetType.DROP -> R.string.workout_set_type_drop
    SetType.FAILURE -> R.string.workout_set_type_failure
    SetType.REST_PAUSE -> R.string.workout_set_type_rest_pause
    SetType.CLUSTER -> R.string.workout_set_type_cluster
}

@Composable
private fun historySetTypeColor(type: SetType): Color {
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
private fun HistoryValueDialog(
    edit: HistoryValueEdit,
    weightTitle: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(edit) { mutableStateOf(edit.initial) }
    val title = when (edit.field) {
        HistoryEditField.REPS -> R.string.history_edit_reps_title
        HistoryEditField.REPS_RIGHT -> R.string.workout_reps_right_title
        HistoryEditField.WEIGHT -> weightTitle
        HistoryEditField.RIR -> R.string.history_edit_rir_title
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input ->
                    text = if (edit.field == HistoryEditField.WEIGHT) {
                        input.filter { it.isDigit() || it == '.' || it == ',' }
                    } else {
                        input.filter(Char::isDigit)
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (edit.field == HistoryEditField.WEIGHT) KeyboardType.Decimal else KeyboardType.Number,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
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
private fun HistoryStepStepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onEdit: (() -> Unit)? = null,
) {
    val colors = LocalExtendedColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.bgRaised)
                .feedbackClick(onClick = onMinus),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
        val valueModifier = if (onEdit != null) {
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .feedbackClick(onClick = onEdit)
        } else {
            Modifier.weight(1f)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            modifier = valueModifier,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.bgRaised)
                .feedbackClick(onClick = onPlus),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
    }
}

private fun setSummary(
    sets: List<SessionSetData>,
    isBodyWeight: Boolean,
    bodyWeightKg: Double?,
): String {
    val parts = sets.mapNotNull { setData ->
        val log = setData.log
        if (log?.completed == true && setData.set.setType != SetType.WARMUP) {
            val left = log.reps ?: 0
            val repsLabel = if (setData.set.isPerSide) {
                "$left/${log.repsRight ?: left}"
            } else {
                left.toString()
            }
            val weight = BodyWeightLoad.effectiveWeightKg(log.weightKg, bodyWeightKg, isBodyWeight)
            "${formatWeight(weight)}×$repsLabel"
        } else {
            null
        }
    }
    return if (parts.isEmpty()) "—" else parts.joinToString(" · ")
}

private fun formatVolume(kg: Double): String =
    if (kg >= 1000.0) {
        String.format(Locale.ROOT, "%.1f t", kg / 1000.0).replace('.', ',')
    } else {
        "${kg.roundToInt()} kg"
    }

private fun formatWeight(value: Double): String =
    if (abs(value - value.roundToInt()) < 0.001) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", value).trimEnd('0').trimEnd('.')
    }

@Composable
fun HistoryDayHost(
    state: ProgressUiState,
    locale: Locale,
    viewModel: ProgressViewModel,
    onOpenWorkout: () -> Unit,
) {
    val looseSessionName = stringResource(R.string.history_loose_session_name)
    state.historyDay?.let { day ->
        HistoryDaySheet(
            day = day,
            canRepeat = state.historyDayCanRepeat,
            canAddLooseSet = !day.date.isAfter(state.today),
            canAddSession = !day.date.isAfter(state.today),
            sessionOptions = state.historySessionOptions,
            sessionPickerVisible = state.historySessionPickerVisible,
            bodyWeightKg = state.bodyWeightKg,
            defaultTargetRir = state.defaultTargetRir,
            exerciseRirOverrides = state.exerciseRirOverrides,
            gender = if (state.sex == Sex.FEMALE) "female" else "male",
            picker = state.historyExercisePicker,
            locale = locale,
            onDismiss = viewModel::closeHistoryDay,
            onSaveExercise = { exerciseId, edits, onDone ->
                viewModel.saveHistoryExercise(exerciseId, edits, onDone)
            },
            onAddSet = viewModel::addHistorySet,
            onDeleteSet = viewModel::deleteHistorySet,
            onRemoveExercise = viewModel::removeHistoryExercise,
            onDeleteSession = viewModel::deleteHistorySession,
            onRepeat = { sessionId -> viewModel.repeatHistorySession(sessionId, onOpenWorkout) },
            onOpenLoosePicker = viewModel::openHistoryExercisePicker,
            onCloseLoosePicker = viewModel::closeHistoryExercisePicker,
            onSearchLoosePicker = viewModel::searchHistoryExercisePicker,
            onPickLooseExercise = { exerciseId ->
                viewModel.addHistoryLooseExercise(exerciseId, looseSessionName)
            },
            onOpenSessionPicker = viewModel::openHistorySessionPicker,
            onCloseSessionPicker = viewModel::closeHistorySessionPicker,
            onPickSession = viewModel::addHistorySession,
        )
    }
}
