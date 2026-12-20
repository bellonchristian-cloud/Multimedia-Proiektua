package eus.christian.myapplication.feature.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.core.designsystem.feedback.rememberFeedback
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.FilterChip
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.contentLanguage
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !state.cardioOnly,
                onClick = { viewModel.setCardioOnly(false) },
                label = { Text(stringResource(R.string.session_type_strength)) },
            )
            FilterChip(
                selected = state.cardioOnly,
                onClick = { viewModel.setCardioOnly(true) },
                label = { Text(stringResource(R.string.session_type_cardio)) },
            )
        }
        Spacer(Modifier.height(8.dp))
        val allLabel = stringResource(R.string.library_filter_all)
        if (!state.cardioOnly) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterDropdown(
                    label = stringResource(R.string.library_filter_body_part),
                    value = state.muscleGroupFilter?.let { state.muscleGroupLabels[it] ?: it } ?: allLabel,
                    options = state.muscleGroups.map { it to (state.muscleGroupLabels[it] ?: it) },
                    allLabel = allLabel,
                    onSelect = viewModel::setMuscleGroupFilter,
                    modifier = Modifier.weight(1f),
                )
                FilterDropdown(
                    label = stringResource(R.string.library_filter_equipment),
                    value = state.equipmentFilter?.let { state.equipmentLabels[it] ?: it } ?: allLabel,
                    options = state.visibleEquipments.map { it to (state.equipmentLabels[it] ?: it) },
                    allLabel = allLabel,
                    onSelect = viewModel::setEquipmentFilter,
                    modifier = Modifier.weight(1f),
                )
            }
            val emphasisOptions = state.visibleMuscleEmphasisOptions
            if (emphasisOptions.isNotEmpty() || state.muscleGroupFilter == null) {
                Spacer(Modifier.height(8.dp))
                FilterDropdown(
                    label = stringResource(R.string.library_filter_muscle_emphasis),
                    value = state.muscleEmphasisFilter?.let {
                        state.muscleEmphasisLabels[it] ?: it
                    } ?: allLabel,
                    options = emphasisOptions.map {
                        it to (state.muscleEmphasisLabels[it] ?: it)
                    },
                    allLabel = allLabel,
                    onSelect = viewModel::setMuscleEmphasisFilter,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            FilterDropdown(
                label = stringResource(R.string.library_filter_equipment),
                value = state.equipmentFilter?.let { state.equipmentLabels[it] ?: it } ?: allLabel,
                options = state.visibleEquipments.map { it to (state.equipmentLabels[it] ?: it) },
                allLabel = allLabel,
                onSelect = viewModel::setEquipmentFilter,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(8.dp))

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
                            if (item.row.exercise.isCardio) {
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = "CARDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                )
                            }
                        }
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
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = {
                feedback(UiSound.SELECTION)
                expanded = true
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.textSecondary,
            )
        }
        DropdownMenu(
            expanded = expanded,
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
