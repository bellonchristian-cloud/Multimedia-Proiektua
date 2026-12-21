package eus.christian.myapplication.feature.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import eus.christian.myapplication.core.designsystem.feedback.rememberFeedback
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.entity.exerciseType
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.model.ExerciseRole
import eus.christian.myapplication.domain.model.ExerciseType
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick

@Composable
fun LibraryScreen(
    onBack: (() -> Unit)? = null,
    onOpenExercise: (String) -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val lang = contentLanguage(configuration.locales[0].language)
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(lang) {
        viewModel.load(lang, query)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(
            title = stringResource(R.string.library_title),
            onBack = onBack,
            trailing = {
                Text(
                    text = state.totalCount.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary,
                )
            },
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                viewModel.setQuery(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            placeholder = { Text(stringResource(R.string.library_search_hint)) },
        )
        Spacer(Modifier.height(8.dp))
        val allLabel = stringResource(R.string.library_filter_all)
        val cardioLabel = stringResource(R.string.session_type_cardio)
        val strengthLabel = stringResource(R.string.session_type_strength)
        val isometricLabel = stringResource(R.string.session_type_isometric)
        val stretchLabel = stringResource(R.string.session_type_stretch)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GroupedFilterDropdown(
                label = stringResource(R.string.library_filter_body_part),
                value = state.muscleGroupFilter?.let { state.muscleGroupLabels[it] ?: it } ?: allLabel,
                groups = libraryMuscleAreaGroups.map { areaGroup ->
                    FilterGroup(
                        key = areaGroup.area.id,
                        title = stringResource(areaGroup.area.labelRes),
                        options = areaGroup.groupIds.mapNotNull { id ->
                            state.muscleGroupLabels[id]?.let { label -> id to label }
                        },
                    )
                },
                selectedKey = state.muscleGroupFilter,
                allLabel = allLabel,
                onSelect = viewModel::setMuscleGroupFilter,
                enabled = state.exerciseType != ExerciseType.CARDIO,
                modifier = Modifier.weight(1.0f),
            )
            FilterDropdown(
                label = stringResource(R.string.library_filter_equipment),
                value = state.equipmentFilter?.let { state.equipmentLabels[it] ?: it } ?: allLabel,
                options = state.visibleEquipments.map { it to (state.equipmentLabels[it] ?: it) },
                allLabel = allLabel,
                onSelect = viewModel::setEquipmentFilter,
                modifier = Modifier.weight(0.9f),
            )
            FilterDropdown(
                label = stringResource(R.string.library_filter_type),
                value = when (state.exerciseType) {
                    ExerciseType.STRENGTH -> strengthLabel
                    ExerciseType.ISOMETRIC -> isometricLabel
                    ExerciseType.CARDIO -> cardioLabel
                    ExerciseType.STRETCH -> stretchLabel
                },
                options = listOf(
                    "strength" to strengthLabel,
                    "isometric" to isometricLabel,
                    "cardio" to cardioLabel,
                    "stretch" to stretchLabel,
                ),
                allLabel = allLabel,
                onSelect = { key ->
                    val type = when (key) {
                        "isometric" -> ExerciseType.ISOMETRIC
                        "cardio" -> ExerciseType.CARDIO
                        "stretch" -> ExerciseType.STRETCH
                        else -> ExerciseType.STRENGTH
                    }
                    viewModel.setExerciseType(type)
                },
                showAllOption = false,
                modifier = Modifier.weight(1.2f),
            )
        }
        if (state.exerciseType == ExerciseType.STRENGTH) {
            Spacer(Modifier.height(8.dp))
            FilterDropdown(
                label = stringResource(R.string.library_filter_muscle_emphasis),
                value = state.muscleEmphasisFilter?.let {
                    state.muscleEmphasisLabels[it] ?: it
                } ?: allLabel,
                options = state.visibleMuscleEmphasisOptions.map {
                    it to (state.muscleEmphasisLabels[it] ?: it)
                },
                allLabel = allLabel,
                onSelect = viewModel::setMuscleEmphasisFilter,
                modifier = Modifier.fillMaxWidth(),
            )
            val emphasisFilter = state.muscleEmphasisFilter
            if (emphasisFilter != null) {
                val emphasisFallbackActive = state.rows.isNotEmpty() &&
                    state.rows.none { (it.primaryMuscleStimuli[emphasisFilter] ?: 0.0) > 0.0 }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        if (emphasisFallbackActive) {
                            R.string.library_emphasis_fallback_hint
                        } else {
                            R.string.library_emphasis_sorted_hint
                        },
                        state.muscleEmphasisLabels[emphasisFilter] ?: emphasisFilter,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val emphasisFilterActive = state.muscleEmphasisFilter?.takeIf {
            state.exerciseType == ExerciseType.STRENGTH
        }

        when {
            state.loading && state.rows.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = colors.accent)
            }

            state.error != null -> EmberCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text(
                        text = stringResource(R.string.common_error),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.danger,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = state.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }

            state.rows.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.library_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                items(items = state.rows, key = { it.row.exercise.id }) { item ->
                    EmberCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .feedbackClick(sound = UiSound.SELECTION) { onOpenExercise(item.row.exercise.id) },
                        padding = 14.dp,
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ExerciseThumbnail(imageAsset = item.row.exercise.imageAsset)
                                Spacer(Modifier.size(12.dp))
                                Column(Modifier.weight(1f)) {
                                    SectionLabel("${item.row.exercise.id} · ${item.categoryLabel}")
                                    Spacer(Modifier.height(4.dp))
                                    val original = ExerciseNameFormatter.withoutVariant(item.row.exercise.nameOriginal)
                                    val translated = ExerciseNameFormatter.withoutVariant(item.row.displayName ?: original)
                                    Text(
                                        text = translated,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                    )
                                    if (!original.equals(translated, ignoreCase = true)) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = original,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textTertiary,
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${item.equipmentLabel} · ${item.targetLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                val typeBadge = when (item.row.exercise.exerciseType) {
                                    ExerciseType.CARDIO -> "CARDIO"
                                    ExerciseType.ISOMETRIC -> isometricLabel
                                    ExerciseType.STRETCH -> stretchLabel
                                    ExerciseType.STRENGTH -> null
                                }
                                if (typeBadge != null) {
                                    Spacer(Modifier.size(8.dp))
                                    Text(
                                        text = typeBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                    )
                                }
                            }
                            if (emphasisFilterActive != null) {
                                val primaryStimulus = item.primaryMuscleStimuli[emphasisFilterActive] ?: 0.0
                                val stimulus = if (primaryStimulus > 0.0) {
                                    primaryStimulus
                                } else {
                                    item.allMuscleStimuli[emphasisFilterActive] ?: 0.0
                                }
                                val percent = if (stimulus > 0.0) {
                                    ((stimulus / item.maxMuscleStimulus) * 100.0)
                                        .roundToInt()
                                        .coerceIn(1, 100)
                                } else {
                                    0
                                }
                                val fraction = percent / 100f
                                val muscleLabel = state.muscleEmphasisLabels[emphasisFilterActive]
                                    ?: emphasisFilterActive
                                val fallbackRoleLabel = if (primaryStimulus <= 0.0) {
                                    when (item.muscleRoles[emphasisFilterActive]) {
                                        ExerciseRole.SECONDARY -> stringResource(R.string.exercise_role_secondary)
                                        ExerciseRole.STABILIZER -> stringResource(R.string.exercise_role_stabilizer)
                                        else -> null
                                    }
                                } else {
                                    null
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (fallbackRoleLabel != null) {
                                            stringResource(
                                                R.string.library_emphasis_role_strength,
                                                muscleLabel,
                                                fallbackRoleLabel,
                                                percent,
                                            )
                                        } else {
                                            stringResource(
                                                R.string.library_emphasis_strength,
                                                muscleLabel,
                                                percent,
                                            )
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(colors.bgRaised2),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .fillMaxHeight()
                                                .background(colors.accent),
                                        )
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

private data class FilterGroup(
    val key: String,
    val title: String,
    val options: List<Pair<String, String>>,
)

@Composable
private fun GroupedFilterDropdown(
    label: String,
    value: String,
    groups: List<FilterGroup>,
    selectedKey: String?,
    allLabel: String,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var expandedAreas by remember { mutableStateOf(emptyList<String>()) }
    if (!enabled && expanded) expanded = false
    val labelColor = if (enabled) colors.textSecondary else colors.textTertiary.copy(alpha = 0.65f)
    val valueColor = if (enabled) colors.textPrimary else colors.textTertiary.copy(alpha = 0.65f)
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = {
                feedback(UiSound.SELECTION)
                if (!expanded) {
                    val selectedArea = selectedKey?.let { libraryMuscleAreaFor(it)?.id }
                    if (selectedArea != null && selectedArea !in expandedAreas) {
                        expandedAreas = expandedAreas + selectedArea
                    }
                }
                expanded = true
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(allLabel) },
                onClick = {
                    feedback(UiSound.SELECTION)
                    expanded = false
                    onSelect(null)
                },
            )
            groups.forEach { group ->
                val areaExpanded = group.key in expandedAreas
                DropdownMenuItem(
                    text = {
                        Text(
                            text = group.title,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = if (areaExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        feedback(UiSound.SELECTION)
                        expandedAreas = if (areaExpanded) {
                            expandedAreas - group.key
                        } else {
                            expandedAreas + group.key
                        }
                    },
                )
                if (areaExpanded) {
                    group.options.forEach { (key, optionLabel) ->
                        val selected = key == selectedKey
                        DropdownMenuItem(
                            text = {
                                Row(modifier = Modifier.padding(start = 16.dp)) {
                                    Text(
                                        text = optionLabel,
                                        color = if (selected) colors.accent else colors.textPrimary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                            },
                            onClick = {
                                feedback(UiSound.SELECTION)
                                expanded = false
                                onSelect(key)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterDropdown(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    allLabel: String,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showAllOption: Boolean = true,
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (!enabled && expanded) expanded = false
    val labelColor = if (enabled) colors.textSecondary else colors.textTertiary.copy(alpha = 0.65f)
    val valueColor = if (enabled) colors.textPrimary else colors.textTertiary.copy(alpha = 0.65f)
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = {
                feedback(UiSound.SELECTION)
                expanded = true
            },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
        ) {
            if (showAllOption) {
                DropdownMenuItem(
                    text = { Text(allLabel) },
                    onClick = {
                        feedback(UiSound.SELECTION)
                        expanded = false
                        onSelect(null)
                    },
                )
            }
            options.forEach { (key, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        feedback(UiSound.SELECTION)
                        expanded = false
                        onSelect(key)
                    },
                )
            }
        }
    }
}
