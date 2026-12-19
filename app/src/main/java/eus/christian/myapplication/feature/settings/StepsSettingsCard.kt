package eus.christian.myapplication.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.ToggleSettingRow
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors

@Composable
fun StepsSettingsCard(viewModel: StepsSettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalExtendedColors.current
    val context = LocalContext.current
    val activityPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACTIVITY_RECOGNITION] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.enableSensorTracking()
        } else {
            viewModel.onPermissionDenied()
        }
    }
    val healthPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.containsAll(viewModel.healthPermissions)) {
            viewModel.enableHealthConnectTracking()
        } else {
            viewModel.onPermissionDenied()
        }
    }
    val trackingActive = state.trackingEnabled &&
        (!state.healthConnectAvailable || state.healthConnectGranted)

    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.settings_steps_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            ToggleSettingRow(
                title = stringResource(R.string.settings_steps_toggle),
                subtitle = null,
                checked = trackingActive,
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        viewModel.disableTracking()
                    } else if (state.healthConnectAvailable) {
                        if (state.healthConnectGranted) {
                            viewModel.enableHealthConnectTracking()
                        } else {
                            healthPermissionLauncher.launch(viewModel.healthPermissions)
                        }
                    } else {
                        val permissions = mutableListOf(Manifest.permission.ACTIVITY_RECOGNITION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        activityPermissionLauncher.launch(permissions.toTypedArray())
                    }
                },
            )
            if (state.permissionError) {
                Text(
                    text = stringResource(R.string.steps_permission_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger,
                )
            }
        }
    }
}
