package eus.christian.myapplication.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.DayMark
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.MetricCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.Sparkline
import eus.christian.myapplication.core.designsystem.components.WeekStrip
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.feature.common.BackHeader

@Composable
fun ComponentGalleryScreen(onBack: () -> Unit) {
    val colors = LocalExtendedColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BackHeader(title = stringResource(R.string.gallery_title), onBack = onBack)
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                SectionLabel(stringResource(R.string.gallery_card_label))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.gallery_card_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.gallery_card_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                label = stringResource(R.string.gallery_metric_label),
                value = "68",
                unit = stringResource(R.string.gallery_metric_unit),
                modifier = Modifier.weight(1f),
            )
            EmberCard(modifier = Modifier.weight(1f), padding = 14.dp) {
                Column {
                    SectionLabel(stringResource(R.string.gallery_chart_label))
                    Spacer(Modifier.height(10.dp))
                    Sparkline(
                        points = listOf(10f, 14f, 12f, 20f, 18f, 26f, 30f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    )
                }
            }
        }
        PillButton(
            text = stringResource(R.string.gallery_button),
            onClick = {},
            leadingIcon = Icons.Outlined.Add,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularIconButton(
                icon = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.gallery_button),
                onClick = {},
            )
            CircularIconButton(
                icon = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.gallery_button),
                onClick = {},
                filled = true,
            )
        }
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            WeekStrip(
                days = listOf(
                    "L" to DayMark.DONE,
                    "M" to DayMark.DONE,
                    "X" to DayMark.REST,
                    "J" to DayMark.EMPTY,
                    "V" to DayMark.EMPTY,
                    "S" to DayMark.REST,
                    "D" to DayMark.REST,
                ),
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}
