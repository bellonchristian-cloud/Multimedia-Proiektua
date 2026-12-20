package eus.christian.myapplication.feature.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.ExerciseMuscleEntity
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.ExerciseTimerDialog
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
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
    val categoryLabel = state.categoryLabels[lang] ?: state.categoryLabels["es"].orEmpty()
    val equipmentLabel = state.equipmentLabels[lang] ?: state.equipmentLabels["es"].orEmpty()
    val muscleLabels = state.muscleLabels[lang] ?: state.muscleLabels["es"].orEmpty()
    val targetLabel = state.targetLabels[lang] ?: state.targetLabels["es"] ?: exercise.target
    var showTimerDialog by remember { mutableStateOf(false) }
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
                .aspectRatio(1f)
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
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                SectionLabel("$categoryLabel · $equipmentLabel")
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
                        Text(
                            text = partLabels[part.muscleId] ?: part.muscleId,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (part.relativePercent >= 100) colors.textPrimary else colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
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
