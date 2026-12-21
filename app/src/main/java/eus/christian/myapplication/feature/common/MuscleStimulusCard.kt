package eus.christian.myapplication.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.FilterChip
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.media.MuscleBodyAsset
import eus.christian.myapplication.core.media.MuscleMapAssets
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.core.util.contentLanguage
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.feature.recovery.MuscleMapCanvas
import eus.christian.myapplication.feature.recovery.MuscleMapZones
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Mapa muscular para una sesión o un plan: colorea cada parte según el estímulo
 * total acumulado (series efectivas ponderadas) y muestra una leyenda numérica.
 * Al tocar un músculo se muestra su estímulo concreto para ajustar volumen.
 */
@Composable
fun MuscleStimulusCard(
    values: Map<String, Double>,
    gender: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val lang = contentLanguage(configuration.locales[0].language)
    val locale = Locale.forLanguageTag(lang)
    val taxonomy = remember(context) { Taxonomy(context) }
    val assets = remember(context) { MuscleMapAssets(context) }
    var side by rememberSaveable { mutableStateOf("front") }
    var asset by remember(gender) { mutableStateOf<MuscleBodyAsset?>(null) }
    var selectedMuscleId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(gender, side) {
        asset = runCatching { assets.load(if (gender == "female") "female" else "male", side) }.getOrNull()
    }
    val mapValues = remember(values) { MuscleMapZones.mergeStimulus(values) }
    val maxValue = remember(mapValues) { mapValues.values.maxOrNull() ?: 0.0 }
    val colorMap = remember(mapValues, maxValue, colors) {
        mapValues.mapValues { (_, raw) ->
            val value = raw.coerceAtLeast(0.0)
            if (value <= 0.0 || maxValue <= 0.0) {
                colors.mutedFill
            } else {
                val t = (value / maxValue).toFloat().coerceIn(0f, 1f)
                if (t <= 0.5f) {
                    lerp(colors.warn, colors.accent, t * 2f)
                } else {
                    lerp(colors.accent, colors.danger, (t - 0.5f) * 2f)
                }
            }
        }
    }
    fun stimulusFor(slug: String): Double {
        val zone = MuscleMapZones.zoneFor(slug)
        mapValues[zone]?.let { return it }
        val group = RecoveryEngine.groupIdFor(slug) ?: return 0.0
        return mapValues.filterKeys { RecoveryEngine.groupIdFor(it) == group }.values.sum()
    }
    Column(modifier = modifier) {
        if (mapValues.isEmpty()) {
            Text(
                text = stringResource(R.string.muscle_stimulus_empty),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = side == "front",
                onClick = { side = "front" },
                label = { Text(stringResource(R.string.recovery_side_front)) },
            )
            FilterChip(
                selected = side == "back",
                onClick = { side = "back" },
                label = { Text(stringResource(R.string.recovery_side_back)) },
            )
        }
        Spacer(Modifier.height(6.dp))
        val bodyAsset = asset
        if (bodyAsset != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val mapRatio = (bodyAsset.viewBox.width / bodyAsset.viewBox.height)
                    .toFloat()
                    .coerceIn(0.30f, 0.85f)
                val mapHeight = (maxWidth / mapRatio).coerceIn(180.dp, 340.dp)
                MuscleMapCanvas(
                    asset = bodyAsset,
                    recovery = emptyMap(),
                    selectedMuscleId = selectedMuscleId,
                    onMuscleClick = { selectedMuscleId = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp)
                        .height(mapHeight),
                    colorsOverride = colorMap,
                    interactive = true,
                    mapDescriptionOverride = stringResource(R.string.muscle_stimulus_title),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(colors.mutedFill, colors.warn, colors.accent, colors.danger),
                    ),
                ),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatStimulus(0.0, locale),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
            Text(
                text = formatStimulus(maxValue / 2.0, locale),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
            Text(
                text = formatStimulus(maxValue, locale),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
        }
        Spacer(Modifier.height(4.dp))
        val selected = selectedMuscleId
        Text(
            text = if (selected != null) {
                stringResource(
                    R.string.muscle_stimulus_selected,
                    taxonomy.muscleLabel(selected, lang),
                    formatStimulus(stimulusFor(selected), locale),
                )
            } else {
                stringResource(R.string.muscle_stimulus_hint)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (selected != null) colors.textPrimary else colors.textSecondary,
        )
    }
}

private fun formatStimulus(value: Double, locale: Locale): String {
    val safe = value.coerceAtLeast(0.0)
    return if (abs(safe - safe.roundToInt()) < 0.05) {
        safe.roundToInt().toString()
    } else {
        String.format(locale, "%.1f", safe)
    }
}
