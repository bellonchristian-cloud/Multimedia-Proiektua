package eus.christian.myapplication.feature.common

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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors

data class AppTopActionsHandler(
    val onOpenSocial: () -> Unit,
    val onOpenSettings: () -> Unit,
)

val LocalAppTopActions = staticCompositionLocalOf<AppTopActionsHandler?> { null }

@Composable
fun AppTopActions(modifier: Modifier = Modifier) {
    val handler = LocalAppTopActions.current ?: return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularIconButton(
            icon = Icons.Outlined.People,
            contentDescription = stringResource(eus.christian.myapplication.R.string.social_title),
            onClick = handler.onOpenSocial,
        )
        CircularIconButton(
            icon = Icons.Outlined.Settings,
            contentDescription = stringResource(eus.christian.myapplication.R.string.common_settings),
            onClick = handler.onOpenSettings,
        )
    }
}

@Composable
fun BackHeader(title: String, onBack: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            CircularIconButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(eus.christian.myapplication.R.string.common_back),
                onClick = onBack,
            )
            Spacer(Modifier.padding(horizontal = 6.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            Spacer(Modifier.padding(horizontal = 4.dp))
            trailing()
        }
    }
}

@Composable
fun PlaceholderScreen(
    title: String,
    sectionLabel: String,
    headline: String,
    body: String,
    onBack: (() -> Unit)? = null,
) {
    val colors = LocalExtendedColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(title = title, onBack = onBack)
        Spacer(Modifier.height(20.dp))
        EmberCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                SectionLabel(sectionLabel)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
    }
}
