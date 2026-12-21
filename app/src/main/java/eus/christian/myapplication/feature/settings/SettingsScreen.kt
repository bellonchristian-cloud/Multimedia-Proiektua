package eus.christian.myapplication.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eus.christian.myapplication.R
import eus.christian.myapplication.core.database.CatalogSeedResult
import eus.christian.myapplication.core.designsystem.components.EmberCard
import eus.christian.myapplication.core.designsystem.components.FilterChip
import eus.christian.myapplication.core.designsystem.components.PillButton
import eus.christian.myapplication.core.designsystem.components.SelectableSettingRow
import eus.christian.myapplication.core.designsystem.components.TextButton
import eus.christian.myapplication.core.designsystem.components.ToggleSettingRow
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.util.TextNormalizer
import eus.christian.myapplication.core.util.applyAppLanguage
import eus.christian.myapplication.data.backup.BackupImportMode
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.ThemeMode
import eus.christian.myapplication.feature.common.BackHeader
import eus.christian.myapplication.feature.common.ExerciseTimerDialog

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    language: AppLanguage,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    defaultRestSec: Int,
    defaultTargetRir: Int,
    restAutoStart: Boolean,
    checkinReminderEnabled: Boolean,
    workoutNotificationsEnabled: Boolean,
    sessionReminderEnabled: Boolean,
    sessionReminderHour: Int,
    catalogState: CatalogSeedResult?,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onSoundEnabledChange: (Boolean) -> Unit,
    onHapticsEnabledChange: (Boolean) -> Unit,
    onDefaultRestSecChange: (Int) -> Unit,
    onDefaultTargetRirChange: (Int) -> Unit,
    onRestAutoStartChange: (Boolean) -> Unit,
    onCheckinReminderEnabledChange: (Boolean) -> Unit,
    onWorkoutNotificationsEnabledChange: (Boolean) -> Unit,
    onSessionReminderEnabledChange: (Boolean) -> Unit,
    onSessionReminderHourChange: (Int) -> Unit,
    onBack: () -> Unit,
    onSocial: () -> Unit,
    onLicenses: () -> Unit,
    onGallery: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    val cycleViewModel: CycleSettingsViewModel = hiltViewModel()
    val cycleState by cycleViewModel.state.collectAsStateWithLifecycle()
    val timerSettingsViewModel: TimerSettingsViewModel = hiltViewModel()
    val timerSettingsState by timerSettingsViewModel.state.collectAsStateWithLifecycle()
    val importViewModel: GymManeImportViewModel = hiltViewModel()
    val importState by importViewModel.state.collectAsStateWithLifecycle()
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importViewModel.importFromUri(uri)
    }
    val backupViewModel: DataBackupViewModel = hiltViewModel()
    val backupState by backupViewModel.state.collectAsStateWithLifecycle()
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) backupViewModel.exportToUri(uri)
    }
    val backupImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupViewModel.prepareImport(uri)
    }
    var query by rememberSaveable { mutableStateOf("") }
    var expandedGroups by remember { mutableStateOf(setOf("appearance")) }
    val normalizedQuery = remember(query) { TextNormalizer.normalize(query) }
    fun matches(vararg texts: String): Boolean {
        if (normalizedQuery.isBlank()) return true
        return texts.any { TextNormalizer.normalize(it).contains(normalizedQuery) }
    }

    // Textos visibles para el buscador y filtrado por grupo.
    val themeLabels = ThemeMode.entries.associateWith { stringResource(themeLabel(it)) }
    val languageLabels = AppLanguage.entries.associateWith { stringResource(languageLabel(it)) }
    val soundTitle = stringResource(R.string.settings_sound)
    val soundSubtitle = stringResource(R.string.settings_sound_subtitle)
    val hapticsTitle = stringResource(R.string.settings_haptics)
    val hapticsSubtitle = stringResource(R.string.settings_haptics_subtitle)
    val trainingTitle = stringResource(R.string.settings_training)
    val defaultTargetRirTitle = stringResource(R.string.settings_training_default_rir)
    val defaultTargetRirSubtitle = stringResource(R.string.settings_training_default_rir_subtitle)
    val timersTitle = stringResource(R.string.settings_timers)
    val defaultRestTitle = stringResource(R.string.settings_timers_default_rest)
    val defaultRestSubtitle = stringResource(R.string.settings_timers_default_rest_subtitle)
    val autoStartTitle = stringResource(R.string.settings_timers_auto_start)
    val autoStartSubtitle = stringResource(R.string.settings_timers_auto_start_subtitle)
    val noRestLabel = stringResource(R.string.settings_timers_no_rest)
    val checkinTitle = stringResource(R.string.settings_notif_checkin)
    val checkinSubtitle = stringResource(R.string.settings_notif_checkin_subtitle)
    val workoutTitle = stringResource(R.string.settings_notif_workout)
    val workoutSubtitle = stringResource(R.string.settings_notif_workout_subtitle)
    val sessionReminderTitle = stringResource(R.string.settings_notif_session)
    val sessionReminderSubtitle = stringResource(R.string.settings_notif_session_subtitle)
    val sessionReminderHourLabel = stringResource(R.string.settings_notif_session_hour)
    val dataTitle = stringResource(R.string.settings_data)
    val dataNote = stringResource(R.string.settings_offline_note)
    val importTitle = stringResource(R.string.settings_import_gymmane)
    val importSubtitle = stringResource(R.string.settings_import_gymmane_subtitle)
    val exportDataTitle = stringResource(R.string.settings_export_data)
    val exportDataSubtitle = stringResource(R.string.settings_export_data_subtitle)
    val importDataTitle = stringResource(R.string.settings_import_data)
    val importDataSubtitle = stringResource(R.string.settings_import_data_subtitle)
    val catalogStatus = when (catalogState) {
        null -> stringResource(R.string.home_catalog_loading)
        is CatalogSeedResult.Error -> stringResource(R.string.home_catalog_error)
        is CatalogSeedResult.Ready -> stringResource(
            R.string.settings_catalog_summary,
            catalogState.exerciseCount,
            catalogState.catalogVersion,
        )
    }
    val socialTitle = stringResource(R.string.settings_social)
    val socialSubtitle = stringResource(R.string.settings_social_subtitle)
    val licensesTitle = stringResource(R.string.licenses_title)
    val licensesSubtitle = stringResource(R.string.settings_licenses_subtitle)
    val galleryTitle = stringResource(R.string.gallery_title)
    val gallerySubtitle = stringResource(R.string.settings_gallery_subtitle)
    val cycleTitle = stringResource(R.string.settings_cycle_title)
    val cycleIntro = stringResource(R.string.settings_cycle_intro)
    val stepsTitle = stringResource(R.string.settings_steps_title)
    val stepsToggleTitle = stringResource(R.string.settings_steps_toggle)
    val stepsSubtitle = stringResource(R.string.settings_steps_subtitle)

    val groupTitles = mapOf(
        "appearance" to stringResource(R.string.settings_appearance),
        "language" to stringResource(R.string.settings_language),
        "cycle" to cycleTitle,
        "feedback" to stringResource(R.string.settings_feedback),
        "training" to trainingTitle,
        "timers" to timersTitle,
        "steps" to stepsTitle,
        "notifications" to stringResource(R.string.settings_notifications),
        "data" to dataTitle,
        "social" to stringResource(R.string.social_title),
        "about" to stringResource(R.string.settings_about),
    )

    val themeTitleMatch = matches(groupTitles.getValue("appearance"))
    val visibleThemes = ThemeMode.entries.filter { themeTitleMatch || matches(themeLabels.getValue(it)) }
    val languageTitleMatch = matches(groupTitles.getValue("language"))
    val visibleLanguages = AppLanguage.entries.filter { languageTitleMatch || matches(languageLabels.getValue(it)) }
    val visibleSounds = matches(soundTitle, soundSubtitle)
    val visibleHaptics = matches(hapticsTitle, hapticsSubtitle)
    val visibleFeedback = visibleSounds || visibleHaptics || matches(groupTitles.getValue("feedback"))
    val visibleTraining = matches(trainingTitle, defaultTargetRirTitle, defaultTargetRirSubtitle)
    val visibleTimers = matches(timersTitle, defaultRestTitle, defaultRestSubtitle, autoStartTitle, autoStartSubtitle, noRestLabel)
    val visibleCheckin = matches(checkinTitle, checkinSubtitle)
    val visibleWorkout = matches(workoutTitle, workoutSubtitle)
    val visibleSessionReminder = matches(sessionReminderTitle, sessionReminderSubtitle, sessionReminderHourLabel)
    val visibleNotifications = visibleCheckin || visibleWorkout || visibleSessionReminder ||
        matches(groupTitles.getValue("notifications"))
    val visibleData = matches(
        dataTitle, dataNote, catalogStatus, importTitle, importSubtitle,
        exportDataTitle, exportDataSubtitle, importDataTitle, importDataSubtitle,
    )
    val visibleSocial = matches(socialTitle, socialSubtitle, groupTitles.getValue("social"))
    val visibleLicenses = matches(licensesTitle, licensesSubtitle)
    val visibleGallery = matches(galleryTitle, gallerySubtitle)
    val visibleAbout = visibleLicenses || visibleGallery || matches(groupTitles.getValue("about"))
    val visibleCycle = cycleState.isFemale && matches(cycleTitle, cycleIntro)
    val visibleSteps = matches(stepsTitle, stepsToggleTitle, stepsSubtitle)
    val visibleGroups = listOf(
        visibleThemes.isNotEmpty() || themeTitleMatch,
        visibleLanguages.isNotEmpty() || languageTitleMatch,
        visibleCycle,
        visibleFeedback,
        visibleTraining,
        visibleTimers,
        visibleSteps,
        visibleNotifications,
        visibleData,
        visibleSocial,
        visibleAbout,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        BackHeader(title = stringResource(R.string.settings_title), onBack = onBack)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        )
        Spacer(Modifier.height(10.dp))
        if (visibleGroups.none { it }) {
            EmberCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }
        }
        val searching = normalizedQuery.isNotBlank()
        fun isExpanded(id: String): Boolean = searching || id in expandedGroups

        // Apariencia
        if (visibleGroups[0]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("appearance"),
                expanded = isExpanded("appearance"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("appearance")) {
                        expandedGroups - "appearance"
                    } else {
                        expandedGroups + "appearance"
                    }
                },
            )
            if (isExpanded("appearance")) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Column {
                        visibleThemes.forEach { mode ->
                            SelectableSettingRow(
                                title = themeLabels.getValue(mode),
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                            )
                        }
                    }
                }
                GroupSeparator()
            }
        }

        // Idioma
        if (visibleGroups[1]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("language"),
                expanded = isExpanded("language"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("language")) {
                        expandedGroups - "language"
                    } else {
                        expandedGroups + "language"
                    }
                },
            )
            if (isExpanded("language")) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Column {
                        visibleLanguages.forEach { item ->
                            SelectableSettingRow(
                                title = languageLabels.getValue(item),
                                selected = language == item,
                                onClick = {
                                    applyAppLanguage(item)
                                    onLanguageChange(item)
                                },
                            )
                        }
                    }
                }
                GroupSeparator()
            }
        }

        // Ciclo y salud femenina
        if (visibleGroups[2]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("cycle"),
                expanded = isExpanded("cycle"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("cycle")) {
                        expandedGroups - "cycle"
                    } else {
                        expandedGroups + "cycle"
                    }
                },
            )
            if (isExpanded("cycle")) {
                CycleSettingsCard(cycleViewModel)
                GroupSeparator()
            }
        }

        // Sonido y vibración
        if (visibleGroups[3]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("feedback"),
                expanded = isExpanded("feedback"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("feedback")) {
                        expandedGroups - "feedback"
                    } else {
                        expandedGroups + "feedback"
                    }
                },
            )
            if (isExpanded("feedback")) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 8.dp) {
                    Column {
                        if (visibleSounds) {
                            ToggleSettingRow(
                                title = soundTitle,
                                subtitle = soundSubtitle,
                                checked = soundEnabled,
                                onCheckedChange = onSoundEnabledChange,
                            )
                        }
                        if (visibleHaptics) {
                            ToggleSettingRow(
                                title = hapticsTitle,
                                subtitle = hapticsSubtitle,
                                checked = hapticsEnabled,
                                onCheckedChange = onHapticsEnabledChange,
                            )
                        }
                    }
                }
                GroupSeparator()
            }
        }

        // Entrenamiento
        if (visibleGroups[4]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("training"),
                expanded = isExpanded("training"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("training")) {
                        expandedGroups - "training"
                    } else {
                        expandedGroups + "training"
                    }
                },
            )
            if (isExpanded("training")) {
                DefaultTargetRirCard(
                    defaultTargetRir = defaultTargetRir,
                    onDefaultTargetRirChange = onDefaultTargetRirChange,
                )
                GroupSeparator()
            }
        }

        // Temporizadores
        if (visibleGroups[5]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("timers"),
                expanded = isExpanded("timers"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("timers")) {
                        expandedGroups - "timers"
                    } else {
                        expandedGroups + "timers"
                    }
                },
            )
            if (isExpanded("timers")) {
                TimerSettingsCard(
                    defaultRestSec = defaultRestSec,
                    autoStart = restAutoStart,
                    overrideState = timerSettingsState,
                    onDefaultRestChange = onDefaultRestSecChange,
                    onAutoStartChange = onRestAutoStartChange,
                    onAdjustOverride = timerSettingsViewModel::setExerciseRest,
                )
                GroupSeparator()
            }
        }

        // Conteo de pasos
        if (visibleGroups[6]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("steps"),
                expanded = isExpanded("steps"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("steps")) {
                        expandedGroups - "steps"
                    } else {
                        expandedGroups + "steps"
                    }
                },
            )
            if (isExpanded("steps")) {
                val stepsViewModel: StepsSettingsViewModel = hiltViewModel()
                StepsSettingsCard(stepsViewModel)
                GroupSeparator()
            }
        }

        // Notificaciones
        if (visibleGroups[7]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("notifications"),
                expanded = isExpanded("notifications"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("notifications")) {
                        expandedGroups - "notifications"
                    } else {
                        expandedGroups + "notifications"
                    }
                },
            )
            if (isExpanded("notifications")) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 8.dp) {
                    Column {
                        if (visibleCheckin) {
                            ToggleSettingRow(
                                title = checkinTitle,
                                subtitle = checkinSubtitle,
                                checked = checkinReminderEnabled,
                                onCheckedChange = onCheckinReminderEnabledChange,
                            )
                        }
                        if (visibleWorkout) {
                            ToggleSettingRow(
                                title = workoutTitle,
                                subtitle = workoutSubtitle,
                                checked = workoutNotificationsEnabled,
                                onCheckedChange = onWorkoutNotificationsEnabledChange,
                            )
                        }
                        if (visibleSessionReminder) {
                            ToggleSettingRow(
                                title = sessionReminderTitle,
                                subtitle = sessionReminderSubtitle,
                                checked = sessionReminderEnabled,
                                onCheckedChange = onSessionReminderEnabledChange,
                            )
                            if (sessionReminderEnabled) {
                                ReminderHourRow(
                                    label = sessionReminderHourLabel,
                                    hour = sessionReminderHour,
                                    onChange = onSessionReminderHourChange,
                                )
                            }
                        }
                    }
                }
                GroupSeparator()
            }
        }

        // Datos locales
        if (visibleGroups[8]) {
            SettingsGroupHeader(
                title = dataTitle,
                expanded = isExpanded("data"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("data")) {
                        expandedGroups - "data"
                    } else {
                        expandedGroups + "data"
                    }
                },
            )
            if (isExpanded("data")) {
                EmberCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            text = catalogStatus,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = dataNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        PillButton(
                            text = importTitle,
                            onClick = { importPicker.launch(arrayOf("*/*")) },
                            enabled = !importState.busy && !backupState.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = importSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        if (importState.busy) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.import_busy),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        importState.error?.let { error ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.import_error, error),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.danger,
                            )
                        }
                        importState.summary?.let { summary ->
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.import_success_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.import_summary_plans,
                                    summary.plansCreated,
                                    summary.planSessionsCreated,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = stringResource(
                                    R.string.import_summary_sessions,
                                    summary.sessionsImported,
                                    summary.setsImported,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            if (summary.sessionsSkipped > 0) {
                                Text(
                                    text = stringResource(R.string.import_summary_skipped, summary.sessionsSkipped),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            if (summary.weightLogsImported > 0 || summary.stepDaysImported > 0) {
                                Text(
                                    text = stringResource(
                                        R.string.import_summary_other,
                                        summary.weightLogsImported,
                                        summary.stepDaysImported,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            if (summary.unmatchedExercises.isNotEmpty()) {
                                Text(
                                    text = stringResource(
                                        R.string.import_summary_unmatched,
                                        summary.unmatchedExercises.size,
                                        summary.unmatchedExercises.joinToString(", "),
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textTertiary,
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        PillButton(
                            text = exportDataTitle,
                            onClick = { exportPicker.launch(backupViewModel.suggestedFileName()) },
                            enabled = !importState.busy && !backupState.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = exportDataSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        PillButton(
                            text = importDataTitle,
                            onClick = { backupImportPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            enabled = !importState.busy && !backupState.busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = importDataSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        if (backupState.busy) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.backup_busy),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        if (backupState.exportDone) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.backup_export_done),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.sage,
                            )
                        }
                        backupState.exportError?.let { error ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.backup_export_error, error),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.danger,
                            )
                        }
                        backupState.importError?.let { error ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.backup_import_error, error),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.danger,
                            )
                        }
                        backupState.importResult?.let { result ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.backup_import_done, result.totalRows),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.sage,
                            )
                        }
                    }
                }
                GroupSeparator()
            }
        }

        // Social
        if (visibleGroups[9]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("social"),
                expanded = isExpanded("social"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("social")) {
                        expandedGroups - "social"
                    } else {
                        expandedGroups + "social"
                    }
                },
            )
            if (isExpanded("social")) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    SelectableSettingRow(
                        title = socialTitle,
                        subtitle = socialSubtitle,
                        selected = false,
                        onClick = onSocial,
                    )
                }
                GroupSeparator()
            }
        }

        // Acerca de
        if (visibleGroups[10]) {
            SettingsGroupHeader(
                title = groupTitles.getValue("about"),
                expanded = isExpanded("about"),
                onToggle = {
                    expandedGroups = if (expandedGroups.contains("about")) {
                        expandedGroups - "about"
                    } else {
                        expandedGroups + "about"
                    }
                },
            )
            if (isExpanded("about")) {
                EmberCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
                    Column {
                        if (visibleLicenses) {
                            SelectableSettingRow(
                                title = licensesTitle,
                                subtitle = licensesSubtitle,
                                selected = false,
                                onClick = onLicenses,
                            )
                        }
                        if (visibleGallery) {
                            SelectableSettingRow(
                                title = galleryTitle,
                                subtitle = gallerySubtitle,
                                selected = false,
                                onClick = onGallery,
                            )
                        }
                    }
                }
                GroupSeparator()
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.settings_version),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }

    backupState.pendingImport?.let { preview ->
        AlertDialog(
            onDismissRequest = backupViewModel::cancelImport,
            title = { Text(stringResource(R.string.backup_import_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(
                            R.string.backup_import_summary,
                            preview.exportedAt ?: "-",
                            preview.appVersion ?: "-",
                            preview.totalRows,
                            preview.nonEmptyTables,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.backup_import_warning_replace),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.backup_import_warning_merge),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { backupViewModel.confirmImport(BackupImportMode.MERGE) }) {
                        Text(stringResource(R.string.backup_import_merge))
                    }
                    TextButton(onClick = { backupViewModel.confirmImport(BackupImportMode.REPLACE) }) {
                        Text(stringResource(R.string.backup_import_replace))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = backupViewModel::cancelImport) {
                    Text(stringResource(R.string.backup_import_cancel))
                }
            },
        )
    }
}

@Composable
private fun DefaultTargetRirCard(
    defaultTargetRir: Int,
    onDefaultTargetRirChange: (Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.settings_training_default_rir_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_training_default_rir),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onDefaultTargetRirChange((defaultTargetRir - 1).coerceAtLeast(0)) }) {
                        Text("−")
                    }
                    Text(
                        text = defaultTargetRir.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                    TextButton(onClick = { onDefaultTargetRirChange((defaultTargetRir + 1).coerceAtMost(10)) }) {
                        Text("+")
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerSettingsCard(
    defaultRestSec: Int,
    autoStart: Boolean,
    overrideState: TimerSettingsUiState,
    onDefaultRestChange: (Int) -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
    onAdjustOverride: (String, Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    var overridesExpanded by remember { mutableStateOf(false) }
    var editingOverride by remember { mutableStateOf<ExerciseTimerOverrideUi?>(null) }
    EmberCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.settings_timers_default_rest_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_timers_default_rest),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onDefaultRestChange((defaultRestSec - 15).coerceAtLeast(0)) }) {
                        Text("−15")
                    }
                    Text(
                        text = if (defaultRestSec <= 0) {
                            stringResource(R.string.settings_timers_no_rest)
                        } else {
                            "$defaultRestSec s"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                    TextButton(onClick = { onDefaultRestChange((defaultRestSec + 15).coerceAtMost(1800)) }) {
                        Text("+15")
                    }
                }
            }
            ToggleSettingRow(
                title = stringResource(R.string.settings_timers_auto_start),
                subtitle = stringResource(R.string.settings_timers_auto_start_subtitle),
                checked = autoStart,
                onCheckedChange = onAutoStartChange,
            )
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .feedbackClick { overridesExpanded = !overridesExpanded }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_timers_exercises, overrideState.overrides.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (overridesExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                )
            }
            if (overridesExpanded) {
                if (overrideState.overrides.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_timers_no_exercise_overrides),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                } else {
                    overrideState.overrides.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .feedbackClick { editingOverride = item }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = if (item.restSec <= 0) {
                                        stringResource(R.string.settings_timers_no_rest)
                                    } else {
                                        "${item.restSec} s"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Text(
                                text = stringResource(R.string.common_edit),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
        }
    }
    val editing = editingOverride
    if (editing != null) {
        ExerciseTimerDialog(
            title = stringResource(R.string.session_rest_specific_title),
            currentRestSec = editing.restSec,
            baseRestSec = overrideState.defaultRestSec,
            onDismiss = { editingOverride = null },
            onConfirm = { seconds ->
                onAdjustOverride(editing.exerciseId, seconds)
                editingOverride = null
            },
        )
    }
}

@Composable
private fun ReminderHourRow(
    label: String,
    hour: Int,
    onChange: (Int) -> Unit,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onChange((hour + 23) % 24) }) { Text("−") }
            Text(
                text = "${hour.toString().padStart(2, '0')}:00",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
            TextButton(onClick = { onChange((hour + 1) % 24) }) { Text("+") }
        }
    }
}

@Composable
private fun SettingsGroupHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .feedbackClick(onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = colors.textSecondary,
        )
    }
}

@Composable
private fun GroupSeparator() {
    val colors = LocalExtendedColors.current
    Spacer(Modifier.height(6.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.border),
    )
    Spacer(Modifier.height(6.dp))
}

private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.DARK -> R.string.settings_theme_dark
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.AMOLED -> R.string.settings_theme_amoled
}

private fun languageLabel(language: AppLanguage): Int = when (language) {
    AppLanguage.SYSTEM -> R.string.settings_language_system
    AppLanguage.SPANISH -> R.string.settings_language_spanish
    AppLanguage.BASQUE -> R.string.settings_language_basque
    AppLanguage.ENGLISH -> R.string.settings_language_english
}
