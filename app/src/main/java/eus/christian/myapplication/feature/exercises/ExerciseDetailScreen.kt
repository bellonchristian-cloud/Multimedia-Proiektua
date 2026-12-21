package eus.christian.myapplication.feature.exercises

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.FilterChip
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.engine.StrengthEvolutionPoint
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.ExerciseRirDialog
import eus.christian.myapplication.feature.common.ExerciseTimerDialog
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json

@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    viewModel: ExerciseDetailViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val lang = contentLanguage(configuration.locales[0].language)
    val locale = Locale.forLanguageTag(lang)

    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.accent)
        }
        return
    }
    val exercise = state.exercise
    if (exercise == null) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            BackHeader(title = stringResource(R.string.library_title), onBack = onBack)
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.library_empty), color = colors.textSecondary)
        }
        return
    }
    val translation = state.translations[lang] ?: state.translations["es"]
    val displayName = ExerciseNameFormatter.withoutVariant(translation?.name ?: exercise.nameOriginal)
    val originalName = ExerciseNameFormatter.withoutVariant(exercise.nameOriginal)
    val mediaPath = exercise.gifAsset.ifBlank { exercise.imageAsset }
    var mediaAspect by remember(mediaPath) { mutableFloatStateOf(1f) }
    val mediaBoxAspect = mediaAspect.coerceIn(1f, 1.95f)
    val categoryLabel = state.categoryLabels[lang] ?: state.categoryLabels["es"].orEmpty()
    val equipmentLabel = state.equipmentLabels[lang] ?: state.equipmentLabels["es"].orEmpty()
    val muscleLabels = state.muscleLabels[lang] ?: state.muscleLabels["es"].orEmpty()
    val targetLabel = state.targetLabels[lang] ?: state.targetLabels["es"] ?: exercise.target
    var showTimerDialog by remember { mutableStateOf(false) }
    var showRirDialog by remember { mutableStateOf(false) }
    val dominantGroupId = state.muscleGroups.firstOrNull()?.groupId
    var expandedMuscleGroups by remember(exercise.id, dominantGroupId) {
        mutableStateOf(dominantGroupId?.let { setOf(it) } ?: emptySet())
    }
    val steps = remember(translation?.instructionStepsJson) {
        val raw = translation?.instructionStepsJson?.takeIf { it.isNotBlank() && it != "[]" } ?: return@remember emptyList()
        runCatching {
            Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(String.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(title = displayName, onBack = onBack)
        Spacer(Modifier.height(14.dp))
        val mediaShape = RoundedCornerShape(24.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(mediaBoxAspect)
                .clip(mediaShape)
                .background(Color.White)
                .border(1.dp, colors.border, mediaShape),
            contentAlignment = Alignment.Center,
        ) {
            if (mediaPath.isNotBlank()) {
                AsyncImage(
                    model = "file:///android_asset/$mediaPath",
                    contentDescription = displayName,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                    onSuccess = { imageState ->
                        val intrinsic = imageState.painter.intrinsicSize
                        if (intrinsic.width > 0f && intrinsic.height > 0f) {
                            mediaAspect = (intrinsic.width / intrinsic.height).coerceAtLeast(1f)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                val stretchLabel = stringResource(R.string.session_type_stretch)
                val isometricLabel = stringResource(R.string.session_type_isometric)
                val typeSuffix = when {
                    exercise.isStretch -> " · $stretchLabel"
                    exercise.isIsometric -> " · $isometricLabel"
                    else -> ""
                }
                SectionLabel("$categoryLabel · $equipmentLabel$typeSuffix")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                if (originalName != displayName) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = originalName,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.library_target_label, targetLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                if (exercise.isStretch) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.exercise_stretch_no_stimulus),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                } else {
                    Spacer(Modifier.height(6.dp))
                    state.muscleGroups.forEach { group ->
                        MuscleGroupSection(
                            group = group,
                            label = muscleLabels[group.groupId] ?: group.groupId,
                            partLabels = muscleLabels,
                            expanded = group.groupId in expandedMuscleGroups,
                            onToggle = {
                                expandedMuscleGroups = if (group.groupId in expandedMuscleGroups) {
                                    expandedMuscleGroups - group.groupId
                                } else {
                                    expandedMuscleGroups + group.groupId
                                }
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val effectiveRestSec = state.restOverrideSec ?: state.defaultRestSec
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                SectionLabel(stringResource(R.string.session_rest_specific_title))
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (effectiveRestSec > 0) {
                            stringResource(R.string.session_rest_summary, effectiveRestSec)
                        } else {
                            stringResource(R.string.session_rest_no_timer)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showTimerDialog = true }) {
                        Text(stringResource(R.string.common_edit))
                    }
                }
                Text(
                    text = if (state.restOverrideSec != null) {
                        stringResource(R.string.session_rest_specific_title)
                    } else {
                        stringResource(R.string.session_rest_default_option, state.defaultRestSec)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        val effectiveTargetRir = state.rirOverride ?: state.defaultTargetRir
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                SectionLabel(stringResource(R.string.exercise_rir_specific_title))
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.exercise_rir_summary, effectiveTargetRir),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showRirDialog = true }) {
                        Text(stringResource(R.string.common_edit))
                    }
                }
                Text(
                    text = if (state.rirOverride != null) {
                        stringResource(R.string.exercise_rir_override_active)
                    } else {
                        stringResource(R.string.exercise_rir_default_option, state.defaultTargetRir)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                val instructions = translation?.instructions?.takeIf { it.isNotBlank() }
                    ?: steps.joinToString(" ").takeIf { it.isNotBlank() }
                    ?: state.translations["es"]?.instructions.orEmpty()
                if (steps.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.library_steps_label))
                    Spacer(Modifier.height(6.dp))
                    steps.forEachIndexed { index, step ->
                        Row(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(
                                text = "${index + 1}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.accent,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } else {
                    SectionLabel(stringResource(R.string.library_instructions_label))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = instructions,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                }
            }
        }
        if (!exercise.isStretch) {
            Spacer(Modifier.height(14.dp))
            ExerciseEvolutionCard(points = state.strengthEvolution, locale = locale)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = exercise.attribution,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(20.dp))
    }
    if (showTimerDialog) {
        ExerciseTimerDialog(
            title = stringResource(R.string.session_rest_specific_title),
            currentRestSec = state.restOverrideSec ?: state.defaultRestSec,
            baseRestSec = state.defaultRestSec,
            onDismiss = { showTimerDialog = false },
            onConfirm = { seconds ->
                viewModel.setExerciseRest(seconds)
                showTimerDialog = false
            },
        )
    }
    if (showRirDialog) {
        ExerciseRirDialog(
            title = stringResource(R.string.exercise_rir_specific_title),
            currentRir = state.rirOverride ?: state.defaultTargetRir,
            defaultRir = state.defaultTargetRir,
            onDismiss = { showRirDialog = false },
            onConfirm = { rir ->
                viewModel.setExerciseRir(rir)
                showRirDialog = false
            },
        )
    }
}

@Composable
private fun MuscleGroupSection(
    group: eus.christian.myapplication.feature.exercises.ExerciseMuscleGroupUi,
    label: String,
    partLabels: Map<String, String>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val groupColor = when (group.role) {
        ExerciseRole.PRIMARY -> colors.accent
        ExerciseRole.SECONDARY -> colors.textSecondary
        ExerciseRole.STABILIZER -> colors.textTertiary
    }
    val groupSymbol = when (group.role) {
        ExerciseRole.PRIMARY -> "●"
        ExerciseRole.SECONDARY -> "○"
        ExerciseRole.STABILIZER -> "◌"
    }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .feedbackClick(onClick = onToggle)
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "$groupSymbol ", color = groupColor)
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(roleLabelRes(group.role)),
                style = MaterialTheme.typography.labelSmall,
                color = groupColor,
                modifier = Modifier.padding(end = 6.dp),
            )
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
            )
        }
        if (expanded) {
            Column(modifier = Modifier.padding(start = 16.dp, bottom = 4.dp)) {
                group.parts.forEach { part ->
                    val partColor = when (part.role) {
                        ExerciseRole.PRIMARY -> colors.accent
                        ExerciseRole.SECONDARY -> colors.textSecondary
                        ExerciseRole.STABILIZER -> colors.textTertiary
                    }
                    val partSymbol = when (part.role) {
                        ExerciseRole.PRIMARY -> "●"
                        ExerciseRole.SECONDARY -> "○"
                        ExerciseRole.STABILIZER -> "◌"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = partLabels[part.muscleId] ?: part.muscleId,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (part.relativePercent >= 100) colors.textPrimary else colors.textSecondary,
                            )
                            Text(
                                text = stringResource(roleLabelRes(part.role)),
                                style = MaterialTheme.typography.labelSmall,
                                color = partColor,
                            )
                        }
                        Text(
                            text = "$partSymbol ${part.relativePercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (part.relativePercent >= 100) colors.accent else partColor,
                        )
                    }
                }
            }
        }
    }
}

private enum class StrengthEvolutionMetric(val labelRes: Int) {
    WEIGHT(R.string.exercise_evolution_metric_weight),
    E1RM(R.string.exercise_evolution_metric_e1rm),
    VOLUME(R.string.exercise_evolution_metric_volume),
    REPS(R.string.exercise_evolution_metric_reps),
}

private fun StrengthEvolutionMetric.value(point: StrengthEvolutionPoint): Double = when (this) {
    StrengthEvolutionMetric.WEIGHT -> point.bestWeightKg
    StrengthEvolutionMetric.E1RM -> point.e1rmKg
    StrengthEvolutionMetric.VOLUME -> point.volumeKg
    StrengthEvolutionMetric.REPS -> point.bestReps.toDouble()
}

private fun StrengthEvolutionMetric.format(value: Double): String = when (this) {
    StrengthEvolutionMetric.REPS -> value.roundToInt().toString()
    else -> "${formatEvolutionWeight(value)} kg"
}

@Composable
private fun StrengthEvolutionMetric.color(): Color {
    val colors = LocalExtendedColors.current
    return when (this) {
        StrengthEvolutionMetric.WEIGHT -> colors.accent
        StrengthEvolutionMetric.E1RM -> colors.sage
        StrengthEvolutionMetric.VOLUME -> colors.info
        StrengthEvolutionMetric.REPS -> colors.warn
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseEvolutionCard(
    points: List<StrengthEvolutionPoint>,
    locale: Locale,
) {
    val colors = LocalExtendedColors.current
    var selectedMetric by remember { mutableStateOf(StrengthEvolutionMetric.WEIGHT) }
    var selectedIndex by remember(points) {
        mutableStateOf(if (points.isEmpty()) 0 else points.lastIndex)
    }
    EmberCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            SectionLabel(stringResource(R.string.strength_evolution_title))
            Spacer(Modifier.height(8.dp))
            if (points.isEmpty()) {
                Text(
                    text = stringResource(R.string.strength_evolution_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StrengthEvolutionMetric.entries.forEach { metric ->
                        val metricColor = metric.color()
                        FilterChip(
                            selected = selectedMetric == metric,
                            onClick = { selectedMetric = metric },
                            label = { Text(stringResource(metric.labelRes)) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(metricColor),
                                )
                            },
                        )
                    }
                }
                val values = points.map { selectedMetric.value(it) }
                val metricColor = selectedMetric.color()
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val latestText = if (selectedMetric == StrengthEvolutionMetric.REPS) {
                        "${values.last().roundToInt()} ${stringResource(R.string.exercise_evolution_reps_unit)}"
                    } else {
                        selectedMetric.format(values.last())
                    }
                    Text(
                        text = latestText,
                        style = MaterialTheme.typography.titleLarge,
                        color = metricColor,
                    )
                    Text(
                        text = points.last().localDate.format(
                            DateTimeFormatter.ofPattern("d MMM yyyy", locale),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                StrengthEvolutionChart(
                    values = values,
                    dates = points.map { it.localDate },
                    color = metricColor,
                    locale = locale,
                    selectedIndex = selectedIndex.coerceIn(0, points.lastIndex),
                    onSelectIndex = { selectedIndex = it },
                )
                points.getOrNull(selectedIndex.coerceIn(0, points.lastIndex))?.let { point ->
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.bgRaised2)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.exercise_evolution_selected_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = point.localDate.format(
                                DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", locale),
                            ).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${stringResource(selectedMetric.labelRes)}: ${selectedMetric.format(selectedMetric.value(point))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = metricColor,
                        )
                        Text(
                            text = "${stringResource(R.string.strength_evo_set)}: " +
                                "${formatEvolutionWeight(point.bestWeightKg)} kg × ${point.bestWeightReps} " +
                                stringResource(R.string.exercise_evolution_reps_unit) +
                                " · ${stringResource(R.string.strength_evo_e1rm)}: ${point.e1rmKg.roundToInt()} kg",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "${stringResource(R.string.strength_evo_volume)}: " +
                                "${formatEvolutionWeight(point.volumeKg)} kg" +
                                " · ${stringResource(R.string.strength_evo_sets)}: ${point.setCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.exercise_evolution_touch_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                SectionLabel(stringResource(R.string.exercise_evolution_history))
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.strength_evo_date),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        modifier = Modifier.weight(1.05f),
                    )
                    Text(
                        text = stringResource(R.string.strength_evo_set),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        modifier = Modifier.weight(1.5f),
                    )
                    Text(
                        text = stringResource(R.string.strength_evo_e1rm),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.15f),
                    )
                }
                points.asReversed().forEach { point ->
                    StrengthEvolutionRow(point = point, locale = locale)
                }
            }
        }
    }
}

@Composable
private fun StrengthEvolutionChart(
    values: List<Double>,
    dates: List<java.time.LocalDate>,
    color: Color,
    locale: Locale,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    val currentOnSelect by rememberUpdatedState(onSelectIndex)
    val minValue = values.minOrNull() ?: 0.0
    val maxValue = values.maxOrNull() ?: 0.0
    val valueRange = maxValue - minValue
    val padding = if (valueRange > 0.0) valueRange * 0.15 else maxOf(maxValue * 0.1, 1.0)
    val low = maxOf(0.0, minValue - padding)
    val high = maxValue + padding
    val span = (high - low).takeIf { it > 0.0 } ?: 1.0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .width(46.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = formatEvolutionWeight(high),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
            Text(
                text = formatEvolutionWeight((high + low) / 2.0),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
            Text(
                text = formatEvolutionWeight(low),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 4.dp)
                .pointerInput(values, dates) {
                    detectTapGestures { offset ->
                        if (values.isEmpty()) return@detectTapGestures
                        if (values.size == 1) {
                            currentOnSelect(0)
                            return@detectTapGestures
                        }
                        val left = 4.dp.toPx()
                        val right = size.width - 4.dp.toPx()
                        val width = (right - left).coerceAtLeast(1f)
                        val fraction = ((offset.x - left) / width).coerceIn(0f, 1f)
                        currentOnSelect((fraction * values.lastIndex).roundToInt().coerceIn(0, values.lastIndex))
                    }
                },
        ) {
            val left = 4.dp.toPx()
            val right = size.width - 4.dp.toPx()
            val top = 0f
            val bottom = size.height
            val chartWidth = right - left
            val chartHeight = bottom - top
            listOf(0f, 0.5f, 1f).forEach { fraction ->
                val y = top + chartHeight * fraction
                drawLine(
                    color = colors.border.copy(alpha = 0.55f),
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            if (values.size == 1) {
                val y = bottom - (((values[0] - low) / span) * chartHeight).toFloat()
                drawCircle(color = color, radius = 5.dp.toPx(), center = Offset(left + chartWidth / 2f, y))
                if (selectedIndex == 0) {
                    drawCircle(
                        color = color,
                        radius = 8.dp.toPx(),
                        center = Offset(left + chartWidth / 2f, y),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                return@Canvas
            }
            val xs = values.indices.map { index ->
                left + chartWidth * index / (values.size - 1)
            }
            val ys = values.map { value ->
                bottom - (((value - low) / span) * chartHeight).toFloat()
            }
            val linePath = Path()
            xs.zip(ys).forEachIndexed { index, (x, y) ->
                if (index == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
            }
            val areaPath = Path().apply {
                moveTo(xs.first(), bottom)
                xs.zip(ys).forEach { (x, y) -> lineTo(x, y) }
                lineTo(xs.last(), bottom)
                close()
            }
            selectedIndex.coerceIn(0, values.lastIndex).let { index ->
                drawLine(
                    color = color.copy(alpha = 0.35f),
                    start = Offset(xs[index], top),
                    end = Offset(xs[index], bottom),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            drawPath(path = areaPath, color = color.copy(alpha = 0.12f))
            drawPath(
                path = linePath,
                color = color,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
            xs.zip(ys).forEachIndexed { index, (x, y) ->
                val selected = index == selectedIndex.coerceIn(0, values.lastIndex)
                if (selected) {
                    drawCircle(
                        color = color.copy(alpha = 0.25f),
                        radius = 9.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
                drawCircle(color = colors.bgRaised, radius = if (selected) 5.5.dp.toPx() else 4.5.dp.toPx(), center = Offset(x, y))
                drawCircle(
                    color = color,
                    radius = if (selected) 4.dp.toPx() else if (index == values.lastIndex) 4.5.dp.toPx() else 3.5.dp.toPx(),
                    center = Offset(x, y),
                )
            }
        }
    }
    val labelIndices = if (dates.size <= 3) {
        dates.indices.toList()
    } else {
        listOf(0, dates.size / 2, dates.lastIndex).distinct()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 54.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        labelIndices.forEach { index ->
            Text(
                text = dates[index].format(DateTimeFormatter.ofPattern("d MMM", locale)),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun StrengthEvolutionRow(
    point: StrengthEvolutionPoint,
    locale: Locale,
) {
    val colors = LocalExtendedColors.current
    val dateText = point.localDate.format(DateTimeFormatter.ofPattern("d MMM yy", locale))
    val setText = "${formatEvolutionWeight(point.weightKg)} kg × ${point.reps}"
    val e1rmText = "${point.e1rmKg.roundToInt()} kg" +
        (point.deltaKg?.let { delta ->
            val sign = if (delta >= 0) "+" else ""
            " ($sign${delta.roundToInt()})"
        } ?: "")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dateText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1.05f),
        )
        Text(
            text = setText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1.5f),
        )
        Text(
            text = e1rmText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.accent,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.15f),
        )
    }
}

private fun roleLabelRes(role: ExerciseRole): Int = when (role) {
    ExerciseRole.PRIMARY -> R.string.exercise_role_primary
    ExerciseRole.SECONDARY -> R.string.exercise_role_secondary
    ExerciseRole.STABILIZER -> R.string.exercise_role_stabilizer
}

private fun formatEvolutionWeight(value: Double): String =
    if (kotlin.math.abs(value - value.roundToInt()) < 0.05) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.getDefault(), "%.1f", value)
    }
