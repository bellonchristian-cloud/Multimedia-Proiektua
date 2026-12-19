package eus.christian.myapplication.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.SessionSetData
import eus.christian.myapplication.domain.model.SetType
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private data class HistorySetDraft(
    val weightKg: Double?,
    val reps: Int?,
    val rir: Int?,
    val completed: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryDaySheet(
    day: DayHistoryDetail,
    canRepeat: Boolean,
    locale: Locale,
    onDismiss: () -> Unit,
    onSaveExercise: (String, List<HistorySetEdit>, () -> Unit) -> Unit,
    onAddSet: (String) -> Unit,
    onDeleteSet: (String) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onRepeat: (String) -> Unit,
) {
    var editingExerciseId by remember(day.date) { mutableStateOf<String?>(null) }
    val editingExercise = editingExerciseId?.let { id ->
        day.sessions.flatMap { it.exercises }.firstOrNull { it.sessionExerciseId == id }
    }
    if (editingExercise != null) {
        ExerciseHistoryEditSheet(
            exercise = editingExercise,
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
                    Text(
                        text = session.session.sessionName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                    session.exercises.forEach { exercise ->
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
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                )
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
                                text = setSummary(exercise.sets),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(start = 18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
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
    onSetChange: () -> Unit,
    onDeleteSet: (String) -> Unit,
    onAddSet: () -> Unit,
    onSave: (List<HistorySetEdit>) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val drafts = remember(exercise.sessionExerciseId) { mutableStateMapOf<String, HistorySetDraft>() }
    LaunchedEffect(exercise.sets) {
        exercise.sets.forEach { setData ->
            if (setData.set.id !in drafts) {
                drafts[setData.set.id] = HistorySetDraft(
                    weightKg = setData.log?.weightKg ?: setData.set.targetWeightKg,
                    reps = setData.log?.reps ?: setData.set.repMin,
                    rir = setData.log?.rir ?: setData.set.targetRir,
                    completed = setData.log?.completed == true,
                )
            }
        }
    }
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
            Spacer(Modifier.height(12.dp))
            exercise.sets.forEach { setData ->
                val draft = drafts[setData.set.id] ?: HistorySetDraft(
                    weightKg = setData.log?.weightKg ?: setData.set.targetWeightKg,
                    reps = setData.log?.reps ?: setData.set.repMin,
                    rir = setData.log?.rir ?: setData.set.targetRir,
                    completed = setData.log?.completed == true,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.bgRaised2)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${setData.set.setIndex + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.width(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.workout_col_reps),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                        )
                        HistoryStepStepper(
                            value = (draft.reps ?: setData.set.repMin).toString(),
                            onMinus = {
                                drafts[setData.set.id] = draft.copy(
                                    reps = ((draft.reps ?: setData.set.repMin) - 1).coerceAtLeast(1),
                                )
                                onSetChange()
                            },
                            onPlus = {
                                drafts[setData.set.id] = draft.copy(
                                    reps = ((draft.reps ?: setData.set.repMin) + 1).coerceAtMost(1000),
                                )
                                onSetChange()
                            },
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1.1f)) {
                        Text(
                            stringResource(R.string.workout_col_weight_kg),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                        )
                        HistoryStepStepper(
                            value = formatWeight(draft.weightKg ?: 0.0),
                            onMinus = {
                                drafts[setData.set.id] = draft.copy(
                                    weightKg = ((draft.weightKg ?: 0.0) - 2.5).coerceAtLeast(0.0),
                                )
                                onSetChange()
                            },
                            onPlus = {
                                drafts[setData.set.id] = draft.copy(
                                    weightKg = (draft.weightKg ?: 0.0) + 2.5,
                                )
                                onSetChange()
                            },
                        )
                    }
                    IconButton(
                        onClick = {
                            drafts.remove(setData.set.id)
                            onDeleteSet(setData.set.id)
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.common_delete),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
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
}

@Composable
private fun HistoryStepStepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.bgRaised)
                .feedbackClick(onClick = onMinus),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.bgRaised)
                .feedbackClick(onClick = onPlus),
            contentAlignment = Alignment.Center,
        ) {
            Text("+", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        }
    }
}

private fun setSummary(sets: List<SessionSetData>): String {
    val parts = sets.mapNotNull { setData ->
        val log = setData.log
        if (log?.completed == true && setData.set.setType != SetType.WARMUP) {
            "${formatWeight(log.weightKg ?: 0.0)}×${log.reps ?: 0}"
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
