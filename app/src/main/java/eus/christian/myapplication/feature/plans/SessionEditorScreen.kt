package eus.christian.myapplication.feature.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.CardioTemplateEntity
import eus.christian.myapplication.core.database.entity.PlanExerciseEntity
import eus.christian.myapplication.core.database.entity.PlanSetEntity
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.SelectionDropdown
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.CardioType
import eus.christian.myapplication.domain.model.Intensity
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.SingleFieldDialog
import eus.christian.myapplication.feature.exercises.ExerciseThumbnail
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun SessionEditorScreen(
    onBack: () -> Unit,
    viewModel: SessionEditorViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by viewModel.picker.collectAsStateWithLifecycle()
    var setDialogTarget by remember { mutableStateOf<PlanSetEntity?>(null) }
    var setDialogExerciseId by remember { mutableStateOf<String?>(null) }
    var setDialogPlanExerciseId by remember { mutableStateOf<String?>(null) }
    var exerciseSettingsTarget by remember { mutableStateOf<PlanExerciseEntity?>(null) }
    var showCardioDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var renameValue by remember { mutableStateOf("") }
    var deleteExerciseTarget by remember { mutableStateOf<PlanExerciseUi?>(null) }
    var expandedExerciseIds by remember { mutableStateOf(setOf<String>()) }

    val session = state.session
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
    if (session == null) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            BackHeader(title = stringResource(R.string.session_title), onBack = onBack)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.session_not_found), color = colors.textSecondary)
        }
        return
    }

    val scrollState = rememberScrollState()
    var orderedExercises by remember { mutableStateOf(state.exercises) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragFromHandle by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    var dragVisualCenterY by remember { mutableStateOf(0f) }
    var dragTargetIndex by remember { mutableStateOf(-1) }
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val localView = LocalView.current
    LaunchedEffect(state.exercises) {
        if (draggingId == null) {
            orderedExercises = state.exercises
        }
    }

    fun updateDragTarget(draggedId: String, visualCenterY: Float) {
        val currentList = orderedExercises
        val currentIndex = currentList.indexOfFirst { it.exercise.id == draggedId }
        if (currentIndex < 0) {
            dragTargetIndex = -1
            return
        }
        var target = currentIndex
        for (index in currentIndex + 1 until currentList.size) {
            val bounds = cardBounds[currentList[index].exercise.id] ?: break
            if (visualCenterY > bounds.center.y) target = index else break
        }
        if (target == currentIndex) {
            for (index in currentIndex - 1 downTo 0) {
                val bounds = cardBounds[currentList[index].exercise.id] ?: break
                if (visualCenterY < bounds.center.y) target = index else break
            }
        }
        dragTargetIndex = target
    }

    fun beginDrag(draggedId: String, fromHandle: Boolean) {
        if (draggingId != null) return
        val bounds = cardBounds[draggedId] ?: return
        draggingId = draggedId
        dragFromHandle = fromHandle
        dragOffsetY = 0f
        dragVisualCenterY = bounds.center.y
        dragTargetIndex = orderedExercises.indexOfFirst { it.exercise.id == draggedId }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragBy(deltaY: Float, fromHandle: Boolean) {
        val draggedId = draggingId ?: return
        if (fromHandle != dragFromHandle) return
        dragOffsetY += deltaY
        dragVisualCenterY += deltaY
        updateDragTarget(draggedId, dragVisualCenterY)
    }

    fun finishDrag(cancel: Boolean, fromHandle: Boolean) {
        val draggedId = draggingId ?: return
        if (fromHandle != dragFromHandle) return
        val currentList = orderedExercises
        val currentIndex = currentList.indexOfFirst { it.exercise.id == draggedId }
        val targetIndex = dragTargetIndex
        draggingId = null
        dragFromHandle = false
        dragOffsetY = 0f
        dragTargetIndex = -1
        if (!cancel && currentIndex >= 0 && targetIndex in currentList.indices && targetIndex != currentIndex) {
            val moved = currentList.toMutableList()
            val item = moved.removeAt(currentIndex)
            moved.add(targetIndex, item)
            orderedExercises = moved
            viewModel.reorderExercises(moved.map { it.exercise.id })
        }
    }

    LaunchedEffect(draggingId) {
        val draggedId = draggingId ?: return@LaunchedEffect
        val edgeMargin = with(density) { 170.dp.toPx() }
        val maxStep = with(density) { 10.dp.toPx() }
        while (isActive && draggingId == draggedId) {
            val viewHeight = localView.height.toFloat()
            if (viewHeight > 0f) {
                val y = dragVisualCenterY
                val speed = when {
                    y < edgeMargin -> -maxStep * ((edgeMargin - y) / edgeMargin).coerceIn(0.2f, 1f)
                    y > viewHeight - edgeMargin -> maxStep * ((y - (viewHeight - edgeMargin)) / edgeMargin).coerceIn(0.2f, 1f)
                    else -> 0f
                }
                if (speed != 0f) {
                    val consumed = scrollState.scrollBy(speed)
                    if (consumed != 0f) {
                        dragOffsetY += consumed
                        updateDragTarget(draggedId, dragVisualCenterY)
                    }
                }
            }
            delay(16)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(
            title = session.name,
            onBack = onBack,
            trailing = {
                CircularIconButton(
                    icon = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.common_edit),
                    onClick = {
                        renameValue = session.name
                        renameDialog = true
                    },
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        SectionLabel(stringResource(sessionTypeLabel(session.type)))
        Spacer(Modifier.height(16.dp))

        SectionLabel(stringResource(R.string.session_exercises_section))
        if (orderedExercises.size > 1) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.session_exercises_reorder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (state.exercises.isEmpty() && session.type != SessionType.CARDIO) {
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.session_exercises_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        val dragFromIndex = orderedExercises.indexOfFirst { it.exercise.id == draggingId }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            orderedExercises.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.border),
                    )
                }
                val expanded = item.exercise.id in expandedExerciseIds
                val isDragging = draggingId == item.exercise.id
                val showTopTargetLine = draggingId != null && !isDragging &&
                    dragTargetIndex == index && dragFromIndex > index
                val showBottomTargetLine = draggingId != null && !isDragging &&
                    dragTargetIndex == index && dragFromIndex < index
                Box(modifier = Modifier.fillMaxWidth()) {
                EmberCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            if (draggingId != item.exercise.id) {
                                cardBounds[item.exercise.id] = coordinates.boundsInRoot()
                            }
                        }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            if (isDragging) {
                                translationY = dragOffsetY
                                scaleX = 1.015f
                                scaleY = 1.015f
                                alpha = 0.96f
                            }
                        }
                        .pointerInput(item.exercise.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { beginDrag(item.exercise.id, fromHandle = false) },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragBy(dragAmount.y, fromHandle = false)
                                },
                                onDragEnd = { finishDrag(cancel = false, fromHandle = false) },
                                onDragCancel = { finishDrag(cancel = true, fromHandle = false) },
                            )
                        },
                    padding = 16.dp,
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .feedbackClick {
                                        expandedExerciseIds = if (expanded) {
                                            expandedExerciseIds - item.exercise.id
                                        } else {
                                            expandedExerciseIds + item.exercise.id
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .pointerInput(item.exercise.id) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    beginDrag(item.exercise.id, fromHandle = true)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragBy(dragAmount.y, fromHandle = true)
                                                },
                                                onDragEnd = { finishDrag(cancel = false, fromHandle = true) },
                                                onDragCancel = { finishDrag(cancel = true, fromHandle = true) },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DragHandle,
                                        contentDescription = stringResource(R.string.session_exercise_reorder),
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Spacer(Modifier.size(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Spacer(Modifier.size(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (item.exercise.restSec > 0) {
                                            stringResource(R.string.session_rest_summary, item.exercise.restSec)
                                        } else {
                                            stringResource(R.string.session_rest_no_timer)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                Icon(
                                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = stringResource(
                                        if (expanded) R.string.session_exercise_collapse else R.string.session_exercise_expand,
                                    ),
                                    tint = colors.textSecondary,
                                )
                            }
                            Spacer(Modifier.size(6.dp))
                            CircularIconButton(
                                icon = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.session_exercise_settings),
                                onClick = { exerciseSettingsTarget = item.exercise },
                            )
                            Spacer(Modifier.size(6.dp))
                            CircularIconButton(
                                icon = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.common_delete),
                                onClick = { deleteExerciseTarget = item },
                            )
                        }
                        if (expanded) {
                            Spacer(Modifier.height(10.dp))
                            item.sets.forEach { planSet ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "#${planSet.setIndex + 1}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textTertiary,
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.set_reps_range, planSet.repMin, planSet.repMax) +
                                                (planSet.targetWeightKg?.let {
                                                    if (item.isBodyWeight) {
                                                        " · " + stringResource(R.string.set_added_weight_short, it.toString())
                                                    } else {
                                                        " · $it kg"
                                                    }
                                                } ?: "") +
                                                (planSet.targetRir?.let { " · RIR $it" } ?: "") +
                                                (if (planSet.isWarmup) " · ${stringResource(R.string.set_warmup)}" else "") +
                                                (if (planSet.isPerSide) " · ${stringResource(R.string.set_per_side)}" else ""),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(R.string.common_edit),
                                        tint = colors.textSecondary,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .feedbackClick {
                                                setDialogPlanExerciseId = item.exercise.id
                                                setDialogTarget = planSet
                                            },
                                    )
                                    Spacer(Modifier.size(10.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.common_delete),
                                        tint = colors.textSecondary,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .feedbackClick { viewModel.deleteSet(planSet.id) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = {
                                setDialogPlanExerciseId = item.exercise.id
                                setDialogTarget = null
                            }) {
                                Text(stringResource(R.string.session_add_set))
                            }
                        }
                    }
                }
                if (showTopTargetLine || showBottomTargetLine) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(if (showTopTargetLine) Alignment.TopCenter else Alignment.BottomCenter)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accent)
                            .zIndex(2f),
                    )
                }
                }
            }
        }

        if (session.type != SessionType.CARDIO) {
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = stringResource(R.string.session_add_exercise),
                onClick = { viewModel.openPicker() },
                leadingIcon = Icons.Outlined.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (session.type != SessionType.STRENGTH) {
            Spacer(Modifier.height(22.dp))
            SectionLabel(stringResource(R.string.session_cardio_section))
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.cardioTemplates.forEach { template ->
                    CardioTemplateRow(template = template, onDelete = { viewModel.deleteCardioTemplate(template.id) })
                }
            }
            Spacer(Modifier.height(8.dp))
            PillButton(
                text = stringResource(R.string.session_add_cardio),
                onClick = { showCardioDialog = true },
                leadingIcon = Icons.Outlined.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (picker.visible) {
        AlertDialog(
            onDismissRequest = { viewModel.closePicker() },
            title = { Text(stringResource(R.string.session_pick_exercise)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = picker.query,
                        onValueChange = { viewModel.searchPicker(it) },
                        placeholder = { Text(stringResource(R.string.library_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        picker.rows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .feedbackClick { viewModel.pickExercise(row.exercise.id) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ExerciseThumbnail(imageAsset = row.exercise.imageAsset)
                                Spacer(Modifier.size(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = row.displayName ?: row.exercise.nameOriginal,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = "${row.exercise.bodyPart} · ${row.exercise.equipment}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.closePicker() }) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }

    setDialogPlanExerciseId?.let { planExerciseId ->
        val targetSet = setDialogTarget
        val planExerciseUi = state.exercises.firstOrNull { it.exercise.id == planExerciseId }
        val initial = targetSet ?: PlanSetEntity(
            id = "new-$planExerciseId",
            planExerciseId = planExerciseId,
            setIndex = 0,
            repMin = 8,
            repMax = 12,
        )
        val isBodyWeightExercise = planExerciseUi?.isBodyWeight == true
        val setFallbackRir = planExerciseUi?.exercise?.targetRir
            ?: planExerciseUi?.exercise?.exerciseId?.let { state.exerciseRirOverrides[it] }
            ?: state.defaultTargetRir
        SetDialog(
            initial = initial,
            isNew = targetSet == null,
            isBodyWeight = isBodyWeightExercise,
            defaultTargetRir = setFallbackRir,
            onDismiss = {
                setDialogTarget = null
                setDialogPlanExerciseId = null
            },
            onConfirm = { updated ->
                if (targetSet != null) {
                    viewModel.updateSet(updated.copy(id = targetSet.id, planExerciseId = targetSet.planExerciseId, setIndex = targetSet.setIndex))
                } else {
                    viewModel.addSet(
                        planExerciseId = planExerciseId,
                        repMin = updated.repMin,
                        repMax = updated.repMax,
                        targetWeightKg = updated.targetWeightKg,
                        targetRir = updated.targetRir,
                        isWarmup = updated.isWarmup,
                        isPerSide = updated.isPerSide,
                    )
                }
                setDialogTarget = null
                setDialogPlanExerciseId = null
            },
        )
    }

    exerciseSettingsTarget?.let { exercise ->
        ExerciseSettingsDialog(
            exercise = exercise,
            defaultRestSec = state.defaultRestSec,
            defaultTargetRir = state.exerciseRirOverrides[exercise.exerciseId] ?: state.defaultTargetRir,
            onDismiss = { exerciseSettingsTarget = null },
            onConfirm = { updated ->
                viewModel.updateExercise(updated)
                exerciseSettingsTarget = null
            },
        )
    }

    if (showCardioDialog) {
        CardioTemplateDialog(
            onDismiss = { showCardioDialog = false },
            onConfirm = { type, durationMin, distanceKm, intensity ->
                viewModel.addCardioTemplate(type, durationMin, distanceKm, intensity)
                showCardioDialog = false
            },
        )
    }

    deleteExerciseTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteExerciseTarget = null },
            title = { Text(stringResource(R.string.session_exercise_delete_title)) },
            text = { Text(stringResource(R.string.session_exercise_delete_message, item.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeExercise(item.exercise.id)
                    deleteExerciseTarget = null
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteExerciseTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (renameDialog) {
        SingleFieldDialog(
            title = stringResource(R.string.common_edit),
            label = stringResource(R.string.session_name_label),
            initial = renameValue,
            onDismiss = { renameDialog = false },
            onConfirm = { name -> viewModel.updateSessionName(name) },
        )
    }
}

@Composable
private fun CardioTemplateRow(template: CardioTemplateEntity, onDelete: () -> Unit) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel(stringResource(cardioTypeLabel(template.cardioType)))
                Spacer(Modifier.height(2.dp))
                val details = buildList {
                    template.targetDurationSec?.let { add("${it / 60} min") }
                    template.targetDistanceKm?.let { add("$it km") }
                    template.targetIntensity?.let { add(stringResource(intensityLabel(it))) }
                }.joinToString(" · ")
                if (details.isNotBlank()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.common_delete),
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .feedbackClick(onClick = onDelete),
            )
        }
    }
}

@Composable
private fun SetDialog(
    initial: PlanSetEntity,
    isNew: Boolean,
    isBodyWeight: Boolean,
    defaultTargetRir: Int,
    onDismiss: () -> Unit,
    onConfirm: (PlanSetEntity) -> Unit,
) {
    var repMin by remember(initial.id) { mutableStateOf(initial.repMin.toString()) }
    var repMax by remember(initial.id) { mutableStateOf(initial.repMax.toString()) }
    var weight by remember(initial.id) { mutableStateOf(initial.targetWeightKg?.toString().orEmpty()) }
    var targetRir by remember(initial.id) { mutableStateOf(initial.targetRir?.toString().orEmpty()) }
    var warmup by remember(initial.id) { mutableStateOf(initial.isWarmup) }
    var perSide by remember(initial.id) { mutableStateOf(initial.isPerSide) }
    val minVal = repMin.toIntOrNull()
    val maxVal = repMax.toIntOrNull()
    val valid = minVal != null && maxVal != null && minVal >= 1 && maxVal >= minVal
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.set_new_title else R.string.set_dialog_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = repMin,
                    onValueChange = { repMin = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_rep_min)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = repMax,
                    onValueChange = { repMax = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_rep_max)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = {
                        Text(
                            stringResource(
                                if (isBodyWeight) R.string.set_target_added_weight else R.string.set_target_weight,
                            ),
                        )
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = targetRir,
                    onValueChange = { targetRir = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_target_rir)) },
                    supportingText = { Text(stringResource(R.string.set_rir_default_hint, defaultTargetRir)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = warmup, onCheckedChange = { warmup = it })
                    Text(stringResource(R.string.set_warmup))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = perSide, onCheckedChange = { perSide = it })
                    Text(stringResource(R.string.set_per_side))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        initial.copy(
                            repMin = minVal!!,
                            repMax = maxVal!!,
                            targetWeightKg = weight.replace(',', '.').toDoubleOrNull(),
                            targetRir = targetRir.toIntOrNull(),
                            isWarmup = warmup,
                            isPerSide = perSide,
                        ),
                    )
                },
                enabled = valid,
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun ExerciseSettingsDialog(
    exercise: PlanExerciseEntity,
    defaultRestSec: Int,
    defaultTargetRir: Int,
    onDismiss: () -> Unit,
    onConfirm: (PlanExerciseEntity) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var restSec by remember(exercise.id) { mutableStateOf(exercise.restSec.toString()) }
    var rir by remember(exercise.id) { mutableStateOf(exercise.targetRir?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_exercise_settings)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.session_rest_specific_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.session_rest_specific_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { restSec = defaultRestSec.toString() }) {
                        Text(stringResource(R.string.session_rest_default_option, defaultRestSec))
                    }
                    listOf(60, 90).forEach { seconds ->
                        TextButton(onClick = { restSec = seconds.toString() }) { Text("$seconds s") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(120, 180).forEach { seconds ->
                        TextButton(onClick = { restSec = seconds.toString() }) { Text("$seconds s") }
                    }
                    TextButton(onClick = { restSec = "0" }) {
                        Text(stringResource(R.string.session_rest_no_timer))
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = restSec,
                    onValueChange = { restSec = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_rest_seconds)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = rir,
                    onValueChange = { rir = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.set_target_rir)) },
                    supportingText = { Text(stringResource(R.string.session_rir_default_hint, defaultTargetRir)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    exercise.copy(
                        restSec = restSec.toIntOrNull()?.coerceIn(0, 1800) ?: exercise.restSec,
                        targetRir = rir.toIntOrNull()?.coerceIn(0, 10),
                    ),
                )
            }) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun CardioTemplateDialog(
    onDismiss: () -> Unit,
    onConfirm: (CardioType, Int?, Double?, Intensity?) -> Unit,
) {
    var type by remember { mutableStateOf(CardioType.RUNNING) }
    var duration by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("") }
    var intensity by remember { mutableStateOf<Intensity?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_add_cardio)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SectionLabel(stringResource(R.string.cardio_type_label))
                Spacer(Modifier.height(6.dp))
                SelectionDropdown(
                    selected = type,
                    options = CardioType.entries,
                    onSelect = { type = it },
                    optionLabel = { stringResource(cardioTypeLabel(it)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.cardio_duration_label)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = distance,
                    onValueChange = { distance = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text(stringResource(R.string.cardio_distance_label)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SectionLabel(stringResource(R.string.cardio_intensity_label))
                Spacer(Modifier.height(6.dp))
                SelectionDropdown(
                    selected = intensity,
                    options = listOf<Intensity?>(null) + Intensity.entries,
                    onSelect = { intensity = it },
                    optionLabel = { item ->
                        if (item == null) {
                            stringResource(R.string.cardio_intensity_none)
                        } else {
                            stringResource(intensityLabel(item))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    type,
                    duration.toIntOrNull(),
                    distance.replace(',', '.').toDoubleOrNull(),
                    intensity,
                )
            }) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

fun cardioTypeLabel(type: CardioType): Int = when (type) {
    CardioType.RUNNING -> R.string.cardio_type_running
    CardioType.WALKING -> R.string.cardio_type_walking
    CardioType.CYCLING -> R.string.cardio_type_cycling
    CardioType.STATIONARY_BIKE -> R.string.cardio_type_stationary_bike
    CardioType.SWIMMING -> R.string.cardio_type_swimming
    CardioType.ROWING -> R.string.cardio_type_rowing
    CardioType.ELLIPTICAL -> R.string.cardio_type_elliptical
    CardioType.STAIR_STEPPER -> R.string.cardio_type_stairs
    CardioType.HIIT -> R.string.cardio_type_hiit
    CardioType.OTHER -> R.string.cardio_type_other
}

fun intensityLabel(intensity: Intensity): Int = when (intensity) {
    Intensity.LOW -> R.string.intensity_low
    Intensity.MODERATE -> R.string.intensity_moderate
    Intensity.HIGH -> R.string.intensity_high
    Intensity.MAX -> R.string.intensity_max
}
