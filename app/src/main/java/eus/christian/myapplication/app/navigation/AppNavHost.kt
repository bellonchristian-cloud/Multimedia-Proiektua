package eus.christian.myapplication.app.navigation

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import eus.christian.myapplication.R
import eus.christian.myapplication.app.MainViewModel
import eus.christian.myapplication.core.designsystem.components.CircularIconButton
import eus.christian.myapplication.core.designsystem.feedback.feedbackClick
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.feature.common.AppTopActionsHandler
import eus.christian.myapplication.feature.common.LocalAppTopActions
import eus.christian.myapplication.feature.exercises.ExerciseDetailScreen
import eus.christian.myapplication.feature.exercises.LibraryScreen
import eus.christian.myapplication.feature.home.HomeScreen
import eus.christian.myapplication.feature.licenses.LicensesScreen
import eus.christian.myapplication.feature.onboarding.OnboardingScreen
import eus.christian.myapplication.feature.plans.PlanDetailScreen
import eus.christian.myapplication.feature.plans.PlansScreen
import eus.christian.myapplication.feature.plans.SessionEditorScreen
import eus.christian.myapplication.feature.progress.ProgressScreen
import eus.christian.myapplication.feature.recovery.RecoveryScreen
import eus.christian.myapplication.feature.settings.ComponentGalleryScreen
import eus.christian.myapplication.feature.settings.SettingsScreen
import eus.christian.myapplication.feature.social.SocialScreen
import eus.christian.myapplication.feature.workout.WorkoutScreen
import kotlinx.coroutines.delay

private val topLevelRoutes = setOf(Routes.HOME, Routes.PERFORMANCE, Routes.RECOVERY, Routes.PROGRESS)

@Composable
fun AppNavHost(
    mainViewModel: MainViewModel,
    openWorkoutRequested: Boolean = false,
    onOpenWorkoutHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val onboardingDone by mainViewModel.onboardingDone.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME
    val colors = LocalExtendedColors.current

    val onboardingState = onboardingDone
    if (onboardingState == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.pageBg),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            CircularProgressIndicator(color = colors.accent)
        }
        return
    }
    if (!onboardingState) {
        OnboardingScreen()
        return
    }

    val topActions = remember(navController) {
        AppTopActionsHandler(
            onOpenSocial = {
                navController.navigate(Routes.SOCIAL) { launchSingleTop = true }
            },
            onOpenSettings = {
                navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
            },
        )
    }

    var showStartCountdown by remember { mutableStateOf(false) }

    LaunchedEffect(openWorkoutRequested) {
        if (openWorkoutRequested) {
            navController.navigate(Routes.WORKOUT) { launchSingleTop = true }
            onOpenWorkoutHandled()
        }
    }

    CompositionLocalProvider(LocalAppTopActions provides topActions) {
    Scaffold(
        containerColor = colors.pageBg,
        contentColor = colors.textPrimary,
        topBar = {
            AppTopBar(
                onOpenHome = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenSocial = topActions.onOpenSocial,
                onOpenSettings = topActions.onOpenSettings,
            )
        },
        bottomBar = {
            if (currentRoute in topLevelRoutes) {
                FloatingBottomBar(
                    selectedRoute = currentRoute,
                    onSelect = { route ->
                        navController.navigate(route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onTrain = { showStartCountdown = true },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenLibrary = { navController.navigate(Routes.LIBRARY) },
                    onOpenPlans = { navController.navigate(Routes.PLANS) },
                    onOpenWorkout = { navController.navigate(Routes.WORKOUT) },
                )
            }
            composable(Routes.PERFORMANCE) {
                ProgressScreen(
                    onOpenPlans = { navController.navigate(Routes.PLANS) },
                    onOpenWorkout = { navController.navigate(Routes.WORKOUT) },
                    onOpenCalendar = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(Routes.PLANS) {
                PlansScreen(
                    onOpenPlan = { planId -> navController.navigate(Routes.planDetail(planId)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.PLAN_DETAIL) {
                PlanDetailScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSession = { sessionId -> navController.navigate(Routes.sessionEditor(sessionId)) },
                )
            }
            composable(Routes.SESSION_EDITOR) {
                SessionEditorScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.RECOVERY) { RecoveryScreen() }
            composable(Routes.PROGRESS) {
                LibraryScreen(
                    onBack = null,
                    onOpenExercise = { exerciseId -> navController.navigate(Routes.exerciseDetail(exerciseId)) },
                )
            }
            composable(Routes.WORKOUT) {
                WorkoutScreen(
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popBackStack(Routes.HOME, inclusive = false) },
                )
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenExercise = { exerciseId -> navController.navigate(Routes.exerciseDetail(exerciseId)) },
                )
            }
            composable(Routes.EXERCISE_DETAIL) {
                ExerciseDetailScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
                val language by mainViewModel.language.collectAsStateWithLifecycle()
                val soundEnabled by mainViewModel.soundEnabled.collectAsStateWithLifecycle()
                val hapticsEnabled by mainViewModel.hapticsEnabled.collectAsStateWithLifecycle()
                val defaultRestSec by mainViewModel.defaultRestSec.collectAsStateWithLifecycle()
                val defaultTargetRir by mainViewModel.defaultTargetRir.collectAsStateWithLifecycle()
                val restAutoStart by mainViewModel.restAutoStart.collectAsStateWithLifecycle()
                val checkinReminderEnabled by mainViewModel.checkinReminderEnabled.collectAsStateWithLifecycle()
                val workoutNotificationsEnabled by mainViewModel.workoutNotificationsEnabled.collectAsStateWithLifecycle()
                val sessionReminderEnabled by mainViewModel.sessionReminderEnabled.collectAsStateWithLifecycle()
                val sessionReminderHour by mainViewModel.sessionReminderHour.collectAsStateWithLifecycle()
                val catalogState by mainViewModel.catalogState.collectAsStateWithLifecycle()
                SettingsScreen(
                    themeMode = themeMode,
                    language = language,
                    soundEnabled = soundEnabled,
                    hapticsEnabled = hapticsEnabled,
                    defaultRestSec = defaultRestSec,
                    defaultTargetRir = defaultTargetRir,
                    restAutoStart = restAutoStart,
                    checkinReminderEnabled = checkinReminderEnabled,
                    workoutNotificationsEnabled = workoutNotificationsEnabled,
                    sessionReminderEnabled = sessionReminderEnabled,
                    sessionReminderHour = sessionReminderHour,
                    catalogState = catalogState,
                    onThemeModeChange = mainViewModel::setThemeMode,
                    onLanguageChange = mainViewModel::setLanguage,
                    onSoundEnabledChange = mainViewModel::setSoundEnabled,
                    onHapticsEnabledChange = mainViewModel::setHapticsEnabled,
                    onDefaultRestSecChange = mainViewModel::setDefaultRestSec,
                    onDefaultTargetRirChange = mainViewModel::setDefaultTargetRir,
                    onRestAutoStartChange = mainViewModel::setRestAutoStart,
                    onCheckinReminderEnabledChange = mainViewModel::setCheckinReminderEnabled,
                    onWorkoutNotificationsEnabledChange = mainViewModel::setWorkoutNotificationsEnabled,
                    onSessionReminderEnabledChange = mainViewModel::setSessionReminderEnabled,
                    onSessionReminderHourChange = mainViewModel::setSessionReminderHour,
                    onBack = { navController.popBackStack() },
                    onSocial = { navController.navigate(Routes.SOCIAL) },
                    onLicenses = { navController.navigate(Routes.LICENSES) },
                    onGallery = { navController.navigate(Routes.GALLERY) },
                )
            }
            composable(Routes.LICENSES) {
                LicensesScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.GALLERY) {
                ComponentGalleryScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SOCIAL) {
                SocialScreen(onBack = { navController.popBackStack() })
            }
        }
    }
    }
    if (showStartCountdown) {
        TrainCountdownDialog(
            onStart = {
                showStartCountdown = false
                navController.navigate(Routes.WORKOUT) { launchSingleTop = true }
            },
            onDismiss = { showStartCountdown = false },
        )
    }
}

@Composable
private fun TrainCountdownDialog(
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    var remaining by remember { mutableStateOf(5) }
    val currentOnStart by rememberUpdatedState(onStart)
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1_000)
            remaining -= 1
        }
        currentOnStart()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.train_countdown_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.train_countdown_body, remaining),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "$remaining",
                    style = MaterialTheme.typography.displaySmall,
                    color = LocalExtendedColors.current.accent,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onStart) { Text(stringResource(R.string.train_countdown_skip)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.train_countdown_exit)) }
        },
    )
}

@Composable
private fun AppTopBar(
    onOpenHome: () -> Unit,
    onOpenSocial: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.pageBg)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(eus.christian.myapplication.R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier
                .weight(1f)
                .feedbackClick(role = Role.Button) { onOpenHome() },
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularIconButton(
                icon = Icons.Outlined.People,
                contentDescription = stringResource(eus.christian.myapplication.R.string.social_title),
                onClick = onOpenSocial,
            )
            CircularIconButton(
                icon = Icons.Outlined.Settings,
                contentDescription = stringResource(eus.christian.myapplication.R.string.common_settings),
                onClick = onOpenSettings,
            )
        }
    }
}
