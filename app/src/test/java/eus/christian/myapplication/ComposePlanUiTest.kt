package eus.christian.myapplication

import android.app.DatePickerDialog
import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.health.HealthConnectManager
import eus.christian.myapplication.data.repository.PlanRepositoryImpl
import eus.christian.myapplication.data.repository.RecoveryRepositoryImpl
import eus.christian.myapplication.data.repository.WorkoutRepositoryImpl
import eus.christian.myapplication.domain.model.OccurrenceStatus
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.SkipReason
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.feature.home.HomeScreen
import eus.christian.myapplication.feature.home.TodayViewModel
import eus.christian.myapplication.feature.plans.PlansScreen
import eus.christian.myapplication.feature.plans.PlansViewModel
import eus.christian.myapplication.feature.progress.ProgressViewModel
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ComposePlanUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var plans: PlanRepositoryImpl
    private lateinit var workouts: WorkoutRepositoryImpl
    private lateinit var preferences: eus.christian.myapplication.core.datastore.AppPreferences
    private val today = LocalDate.of(2026, 12, 18)
    private val clock = FixedClock(Instant.parse("2026-12-18T10:00:00Z"), today)

    @Before
    fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = defaultTestPreferences(context)
        preferences.setWorkoutNotificationsEnabled(false)
        preferences.setCheckinReminderEnabled(false)
        preferences.setSoundEnabled(false)
        preferences.setHapticsEnabled(false)
        plans = PlanRepositoryImpl(database, database.planDao(), database.workoutDao(), clock, preferences)
        workouts = WorkoutRepositoryImpl(
            database = database,
            planDao = database.planDao(),
            workoutDao = database.workoutDao(),
            exerciseDao = database.exerciseDao(),
            clock = clock,
            preferences = preferences,
            context = context,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun seedTodayPlan() {
        seedBenchExercise(database)
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        plans.addExerciseToSession(sessionId, "ex1")
        plans.setScheduleDay(planId, today.dayOfWeek.value, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)
    }

    private fun buildTodayViewModel() = TodayViewModel(
        planRepository = plans,
        workoutRepository = workouts,
        clock = clock,
        context = context,
    )

    private fun buildProgressViewModel(): ProgressViewModel {
        val recovery = RecoveryRepositoryImpl(
            database = database,
            recoveryDao = database.recoveryDao(),
            workoutDao = database.workoutDao(),
            exerciseDao = database.exerciseDao(),
            taxonomy = Taxonomy(context),
            profileDao = database.profileDao(),
            preferences = preferences,
        )
        return ProgressViewModel(
            database = database,
            workoutRepository = workouts,
            planRepository = plans,
            recoveryRepository = recovery,
            workoutDao = database.workoutDao(),
            planDao = database.planDao(),
            profileDao = database.profileDao(),
            progressDao = database.progressDao(),
            stepsDao = database.stepsDao(),
            exerciseDao = database.exerciseDao(),
            taxonomy = Taxonomy(context),
            preferences = preferences,
            clock = clock,
            healthConnectManager = HealthConnectManager(context),
            context = context,
        )
    }

    @Test
    fun createsPlanFromPlansScreen() = runBlocking<Unit> {
        var openedPlanId: String? = null
        val viewModel = PlansViewModel(plans)
        composeRule.setContent {
            AppTheme {
                PlansScreen(onOpenPlan = { openedPlanId = it }, viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Nuevo plan").performClick()
        composeRule.waitUntilIdle {
            composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("Push verano")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Guardar").performClick()
        composeRule.waitUntilIdle { openedPlanId != null }
        composeRule.waitForIdle()

        val created = plans.getPlan(openedPlanId!!)
        assertNotNull(created)
        assertEquals("Push verano", created!!.name)
        assertEquals(ScheduleType.FIXED_WEEKDAYS, created.scheduleType)
        composeRule.onNodeWithText("Push verano").assertExists()
    }

    @Test
    fun skipsPlannedOccurrenceFromHomeScreen() = runBlocking<Unit> {
        seedTodayPlan()
        val todayViewModel = buildTodayViewModel()
        val progressViewModel = buildProgressViewModel()
        composeRule.setContent {
            AppTheme {
                HomeScreen(
                    onOpenLibrary = {},
                    onOpenPlans = {},
                    onOpenWorkout = {},
                    todayViewModel = todayViewModel,
                    progressViewModel = progressViewModel,
                )
            }
        }
        composeRule.waitUntilIdle {
            val state = todayViewModel.state.value
            !state.loading && state.occurrences.any { it.status == OccurrenceStatus.PLANNED }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Saltar").performClick()
        composeRule.waitUntilIdle {
            composeRule.onAllNodesWithText("Saltar día").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Confirmar").performClick()
        composeRule.waitUntilIdle {
            val state = todayViewModel.state.value
            state.occurrences.any { it.status == OccurrenceStatus.SKIPPED_JUSTIFIED }
        }
        composeRule.waitForIdle()

        val occurrence = database.workoutDao().getOccurrencesForDate(today).single()
        assertEquals(OccurrenceStatus.SKIPPED_JUSTIFIED, occurrence.status)
        assertEquals(SkipReason.LACK_OF_TIME.name, database.workoutDao().getOccurrence(occurrence.id)?.skipReason?.name)
        composeRule.onNodeWithText("Sesión saltada").assertExists()

        composeRule.onNodeWithText("Desjustificar").performClick()
        composeRule.waitUntilIdle {
            todayViewModel.state.value.occurrences.any { it.status == OccurrenceStatus.PLANNED }
        }
        composeRule.waitForIdle()
        val restored = database.workoutDao().getOccurrence(occurrence.id)
        assertEquals(OccurrenceStatus.PLANNED, restored?.status)
        assertEquals(null, restored?.skipReason)
        assertEquals(null, restored?.skipNote)
    }

    @Test
    fun reschedulesPlannedOccurrenceFromHomeScreen() = runBlocking<Unit> {
        seedTodayPlan()
        val todayViewModel = buildTodayViewModel()
        val progressViewModel = buildProgressViewModel()
        composeRule.setContent {
            AppTheme {
                HomeScreen(
                    onOpenLibrary = {},
                    onOpenPlans = {},
                    onOpenWorkout = {},
                    todayViewModel = todayViewModel,
                    progressViewModel = progressViewModel,
                )
            }
        }
        composeRule.waitUntilIdle {
            val state = todayViewModel.state.value
            !state.loading && state.occurrences.any { it.status == OccurrenceStatus.PLANNED }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reprogramar").performClick()
        composeRule.waitUntilIdle { ShadowDialog.getLatestDialog() is DatePickerDialog }
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog
        val targetDate = today.plusDays(1)
        dialog.datePicker.updateDate(targetDate.year, targetDate.monthValue - 1, targetDate.dayOfMonth)
        dialog.getButton(DatePickerDialog.BUTTON_POSITIVE).performClick()
        composeRule.waitUntilIdle {
            todayViewModel.state.value.occurrences.singleOrNull()?.status == OccurrenceStatus.RESCHEDULED
        }
        composeRule.waitForIdle()

        val original = database.workoutDao().getOccurrencesForDate(today).single()
        assertEquals(OccurrenceStatus.RESCHEDULED, original.status)
        assertTrue(original.rescheduledToId != null)
        val moved = database.workoutDao().getOccurrence(original.rescheduledToId!!)
        assertEquals(targetDate, moved?.plannedDate)
        assertEquals(OccurrenceStatus.PLANNED, moved?.status)
    }
    @Test
    fun reorderingPlanExercisesPersistsNewOrder() = runBlocking {
        seedBenchExercise(database, id = "ex1", name = "alpha")
        seedBenchExercise(database, id = "ex2", name = "beta")
        seedBenchExercise(database, id = "ex3", name = "gamma")
        val planId = plans.createPlan("Reorder", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Sesión", SessionType.STRENGTH)
        val firstId = plans.addExerciseToSession(sessionId, "ex1")
        val secondId = plans.addExerciseToSession(sessionId, "ex2")
        val thirdId = plans.addExerciseToSession(sessionId, "ex3")
        assertEquals(
            listOf(firstId, secondId, thirdId),
            plans.getPlanExercises(sessionId).map { it.id },
        )

        // Orden parcial: los no incluidos se mantienen al final.
        plans.reorderPlanExercises(sessionId, listOf(thirdId, firstId))
        val reordered = plans.getPlanExercises(sessionId)
        assertEquals(listOf(thirdId, firstId, secondId), reordered.map { it.id })
        assertEquals(listOf(0, 1, 2), reordered.map { it.orderIndex })

        // El orden persistido se recupera igual tras una recarga.
        val reloaded = database.planDao().getExercises(sessionId)
        assertEquals(listOf(thirdId, firstId, secondId), reloaded.map { it.id })
    }

}
