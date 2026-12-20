package eus.christian.myapplication.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.feedback.rememberFeedback
import eus.christian.myapplication.core.designsystem.feedback.UiSound

private data class NavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private val items = listOf(
    NavItem(Routes.HOME, R.string.nav_home, Icons.Outlined.Home),
    NavItem(Routes.PERFORMANCE, R.string.nav_performance, Icons.Outlined.BarChart),
    NavItem(Routes.RECOVERY, R.string.nav_recovery, Icons.Outlined.Healing),
    NavItem(Routes.PROGRESS, R.string.nav_progress, Icons.Outlined.FitnessCenter),
)

@Composable
fun FloatingBottomBar(
    selectedRoute: String,
    onSelect: (String) -> Unit,
    onTrain: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = colors.navBg,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.take(2).forEach { item ->
                    BottomBarItem(item, selectedRoute, onSelect, Modifier.weight(1f))
                }
                Surface(
                    onClick = {
                        feedback(UiSound.START)
                        onTrain()
                    },
                    shape = CircleShape,
                    color = colors.accent,
                    contentColor = colors.onEmber,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(R.string.nav_train),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                items.drop(2).forEach { item ->
                    BottomBarItem(item, selectedRoute, onSelect, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BottomBarItem(
    item: NavItem,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalExtendedColors.current
    val selected = item.route == selectedRoute
    Box(
        modifier = modifier
            .feedbackClick(role = Role.Tab, sound = UiSound.SELECTION) { onSelect(item.route) }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 36.dp)
                .background(if (selected) colors.emberSoft else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = stringResource(item.labelRes),
                tint = if (selected) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
