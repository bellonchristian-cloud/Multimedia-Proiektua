package eus.christian.myapplication.feature.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import eus.christian.myapplication.core.designsystem.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SectionLabel
import eus.christian.myapplication.core.designsystem.components.SelectableSettingRow
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.Sex
import eus.christian.myapplication.feature.settings.StepsSettingsViewModel

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    stepsViewModel: StepsSettingsViewModel = hiltViewModel(),
) {
    val colors = LocalExtendedColors.current
    val stepsState by stepsViewModel.state.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableStateOf(0) }
    var sex by rememberSaveable { mutableStateOf(Sex.MALE) }
    var name by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var stepPermissionError by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { step = 1 }
    val stepsActivityPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACTIVITY_RECOGNITION] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION,
            ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            stepsViewModel.enableSensorTracking()
            stepPermissionError = false
            step = 4
        } else {
            stepPermissionError = true
        }
    }
    val stepsHealthPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (granted.containsAll(stepsViewModel.healthPermissions)) {
            stepsViewModel.enableHealthConnectTracking()
            stepPermissionError = false
            step = 4
        } else {
            stepPermissionError = true
        }
    }
    fun goToBodyStep() {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            step = 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBg)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        if (step > 0) {
            SectionLabel(stringResource(R.string.onboarding_step, step + 1, 5))
            Spacer(Modifier.height(16.dp))
        }
        when (step) {
            0 -> {
                Spacer(Modifier.height(48.dp))
                Text(
                    text = "PumpGrid",
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.accent,
                )
                Spacer(Modifier.height(16.dp))
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.onboarding_feature_plans), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text(stringResource(R.string.onboarding_feature_recovery), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text(stringResource(R.string.onboarding_feature_progress), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text(stringResource(R.string.onboarding_feature_offline), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.onboarding_notifications_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(20.dp))
                PillButton(
                    text = stringResource(R.string.onboarding_start),
                    onClick = { goToBodyStep() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            1 -> {
                Text(
                    text = stringResource(R.string.onboarding_body_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_body_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Column {
                        SelectableSettingRow(
                            title = stringResource(R.string.onboarding_body_male),
                            subtitle = stringResource(R.string.onboarding_body_male_desc),
                            selected = sex == Sex.MALE,
                            onClick = { sex = Sex.MALE },
                        )
                        SelectableSettingRow(
                            title = stringResource(R.string.onboarding_body_female),
                            subtitle = stringResource(R.string.onboarding_body_female_desc),
                            selected = sex == Sex.FEMALE,
                            onClick = { sex = Sex.FEMALE },
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                PillButton(
                    text = stringResource(R.string.onboarding_continue),
                    onClick = { step = 2 },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            2 -> {
                Text(
                    text = stringResource(R.string.onboarding_profile_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_profile_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.onboarding_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = { Text(stringResource(R.string.onboarding_weight_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
                PillButton(
                    text = stringResource(R.string.onboarding_continue),
                    onClick = { step = 3 },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            3 -> {
                Text(
                    text = stringResource(R.string.onboarding_steps_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.onboarding_steps_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(24.dp))
                val stepsActive = stepsState.trackingEnabled &&
                    (!stepsState.healthConnectAvailable || stepsState.healthConnectGranted)
                if (stepsActive) {
                    PillButton(
                        text = stringResource(R.string.onboarding_continue),
                        onClick = { step = 4 },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PillButton(
                        text = stringResource(R.string.steps_enable),
                        onClick = {
                            stepPermissionError = false
                            if (stepsState.healthConnectAvailable) {
                                if (stepsState.healthConnectGranted) {
                                    stepsViewModel.enableHealthConnectTracking()
                                    step = 4
                                } else {
                                    stepsHealthPermissionLauncher.launch(stepsViewModel.healthPermissions)
                                }
                            } else {
                                val permissions = mutableListOf(Manifest.permission.ACTIVITY_RECOGNITION)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                stepsActivityPermissionLauncher.launch(permissions.toTypedArray())
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            stepPermissionError = false
                            step = 4
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.onboarding_steps_skip))
                    }
                }
                if (stepPermissionError) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.steps_permission_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }

            else -> {
                Text(
                    text = stringResource(R.string.onboarding_ready_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(16.dp))
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(
                                R.string.onboarding_summary_body,
                                stringResource(if (sex == Sex.FEMALE) R.string.onboarding_body_female else R.string.onboarding_body_male),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                        if (name.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.onboarding_summary_name, name.trim()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                            )
                        }
                        val weightValue = weight.replace(',', '.').toDoubleOrNull()
                        if (weightValue != null && weightValue > 0) {
                            Text(
                                text = stringResource(R.string.onboarding_summary_weight, weightValue),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.onboarding_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                PillButton(
                    text = stringResource(R.string.onboarding_finish),
                    onClick = {
                        viewModel.complete(
                            sex = sex,
                            name = name,
                            weightKg = weight.replace(',', '.').toDoubleOrNull(),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (step > 0) {
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { step -= 1 }) {
                    Text(stringResource(R.string.common_back))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
