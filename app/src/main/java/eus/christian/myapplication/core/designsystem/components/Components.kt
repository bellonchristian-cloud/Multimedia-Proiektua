package eus.christian.myapplication.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.feedback.rememberFeedback
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalExtendedColors.current.textSecondary,
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier,
    )
}

@Composable
fun EmberCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 20.dp,
    content: @Composable () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val base = modifier
        .clip(MaterialTheme.shapes.large)
        .background(colors.bgRaised)
        .border(BorderStroke(1.dp, colors.border), MaterialTheme.shapes.large)
    val clickable = if (onClick != null) base.feedbackClick(role = Role.Button, onClick = onClick) else base
    Box(modifier = clickable.padding(padding)) {
        content()
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    sound: UiSound = UiSound.CLICK,
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    Button(
        onClick = {
            feedback(sound)
            onClick()
        },
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.ember,
            contentColor = colors.onEmber,
            disabledContainerColor = colors.mutedFill,
            disabledContentColor = colors.textTertiary,
        ),
        contentPadding = contentPadding,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun CircularIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    sound: UiSound = UiSound.CLICK,
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    Surface(
        onClick = {
            feedback(sound)
            onClick()
        },
        shape = CircleShape,
        color = if (filled) colors.accent else colors.bgRaised,
        contentColor = if (filled) colors.onEmber else colors.textPrimary,
        border = if (filled) null else BorderStroke(1.dp, colors.border),
        modifier = modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalExtendedColors.current
    val clickModifier = if (onClick != null) {
        Modifier.feedbackClick(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(colors.bgRaised)
            .border(1.dp, colors.border, MaterialTheme.shapes.large)
            .then(clickModifier)
            .padding(18.dp),
    ) {
        SectionLabel(label)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.displaySmall,
                color = colors.textPrimary,
            )
            if (unit != null) {
                Spacer(Modifier.size(4.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
        if (supporting != null) {
            Spacer(Modifier.height(6.dp))
            Text(text = supporting, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}

@Composable
fun Sparkline(
    points: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = LocalExtendedColors.current.accent,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val min = points.minOrNull() ?: 0f
        val max = points.maxOrNull() ?: 1f
        val range = (max - min).takeIf { it != 0f } ?: 1f
        val path = Path()
        points.forEachIndexed { index, value ->
            val x = size.width * index / (points.size - 1)
            val y = size.height - ((value - min) / range) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
        val lastX = size.width
        val lastY = size.height - ((points.last() - min) / range) * size.height
        drawCircle(color = color, radius = 3.dp.toPx(), center = Offset(lastX - 3.dp.toPx(), lastY))
    }
}

enum class DayMark { EMPTY, DONE, REST }

@Composable
fun WeekStrip(
    days: List<Pair<String, DayMark>>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        days.forEach { (label, mark) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel(label)
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            when (mark) {
                                DayMark.DONE -> colors.ember
                                DayMark.REST -> colors.mutedFill
                                DayMark.EMPTY -> colors.bgRaised
                            },
                        )
                        .border(1.dp, colors.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when (mark) {
                            DayMark.DONE -> "✓"
                            DayMark.REST -> "–"
                            DayMark.EMPTY -> ""
                        },
                        color = when (mark) {
                            DayMark.DONE -> colors.onEmber
                            else -> colors.textSecondary
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun SelectableSettingRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .feedbackClick(sound = UiSound.SELECTION, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) colors.accent else colors.textTertiary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
        }
    }
}


@Composable
fun <T> SelectionDropdown(
    selected: T,
    options: List<T>,
    onSelect: (T) -> Unit,
    optionLabel: @Composable (T) -> String,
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
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = optionLabel(selected),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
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
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = optionLabel(option),
                            color = if (option == selected) colors.accent else colors.textPrimary,
                        )
                    },
                    onClick = {
                        feedback(UiSound.SELECTION)
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
fun ToggleSettingRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .feedbackClick(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            if (subtitle != null) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
