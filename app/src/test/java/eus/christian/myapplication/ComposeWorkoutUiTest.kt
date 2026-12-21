package eus.christian.myapplication

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.data.PublicStatsSyncManager
import eus.christian.myapplication.data.repository.PlanRepositoryImpl
import eus.christian.myapplication.data.repository.WorkoutRepositoryImpl
import eus.christian.myapplication.domain.model.ScheduleType
import eus.christian.myapplication.domain.model.SessionType
import eus.christian.myapplication.domain.model.StepType
import eus.christian.myapplication.domain.model.SetType
import eus.christian.myapplication.feature.workout.WorkoutScreen
import eus.christian.myapplication.feature.workout.WorkoutViewModel
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ComposeWorkoutUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var plans: PlanRepositoryImpl
    private lateinit var workouts: WorkoutRepositoryImpl
    private lateinit var preferences: eus.christian.myapplication.core.datastore.AppPreferences
    private val today = java.time.LocalDate.of(2026, 12, 18)
    private val clock = FixedClock(Instant.parse("2026-12-18T10:00:00Z"), today)

    @Before
    fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = defaultTestPreferences(context)
        preferences.setDefaultTargetRir(2)
        preferences.setWorkoutNotificationsEnabled(false)
        preferences.setSoundEnabled(false)
        preferences.setHapticsEnabled(false)
        preferences.clearWorkoutSnapshot()
        plans = PlanRepositoryImpl(database, database.planDao(), database.workoutDao(), clock, preferences)
        workouts = WorkoutRepositoryImpl(
            database,
            database.planDao(),
            database.workoutDao(),
            database.exerciseDao(),
            clock,
            preferences,
            context,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun startsPlannedSessionAndLogsWorkingSetFromWorkoutScreen() = runBlocking<Unit> {
        seedBenchExercise(database)
        val planId = plans.createPlan("Push", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "ex1")
        val planExercise = plans.getPlanExercises(sessionId).single().copy(restSec = 0)
        plans.updatePlanExercise(planExercise)
        val firstSet = plans.getPlanSets(planExerciseId).first()
        plans.updateSet(
            firstSet.copy(
                repMin = 8,
                repMax = 8,
                targetWeightKg = 60.0,
                targetRir = 2,
            ),
        )
        plans.setScheduleDay(planId, today.dayOfWeek.value, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)

        val publicStats = PublicStatsSyncManager(
            context = context,
            database = database,
            workoutDao = database.workoutDao(),
            progressDao = database.progressDao(),
            preferences = preferences,
            socialRepository = NoopSocialRepository(),
            clock = clock,
        )
        val viewModel = WorkoutViewModel(
            workoutRepository = workouts,
            preferences = preferences,
            clock = clock,
            profileDao = database.profileDao(),
            publicStatsSyncManager = publicStats,
            taxonomy = Taxonomy(context),
            context = context,
        )

        composeRule.setContent {
            AppTheme {
                WorkoutScreen(onBack = {}, onDone = {}, viewModel = viewModel)
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value.detail != null
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("barbell bench press").assertExists()
        composeRule.onNodeWithText("EN CURSO").assertExists()
        composeRule.onNodeWithText("RIR general").assertExists()

        val session = viewModel.state.value.detail!!.session
        assertEquals(eus.christian.myapplication.domain.model.SessionStatus.IN_PROGRESS, session.status)
        val setId = viewModel.state.value.detail!!.exercises.single().sets.first().set.id
        assertEquals(null, database.workoutDao().getSetLog(setId))

        // Pausar la sesión y añadir una serie debe reanudarla automáticamente.
        composeRule.onNodeWithContentDescription("Pausar sesión").performClick()
        composeRule.waitUntilIdle { viewModel.state.value.paused }
        composeRule.onNodeWithText("Añadir serie").performScrollTo().performClick()
        composeRule.waitUntilIdle { !viewModel.state.value.paused }
        composeRule.waitUntilIdle { viewModel.state.value.detail!!.exercises.single().sets.size == 4 }

        composeRule.onAllNodesWithContentDescription("Completar serie")[0].performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value.detail!!.exercises.single().sets.first().log?.completed == true
        }
        composeRule.waitForIdle()

        val log = database.workoutDao().getSetLog(setId)
        assertEquals(true, log?.completed)
        assertEquals(60.0, log?.weightKg)
        assertEquals(8, log?.reps)
        assertEquals(2, log?.rir)
        assertTrue(viewModel.state.value.detail!!.exercises.single().sets.first().log?.completed == true)

        // El RIR general se aplica a las series ya registradas.
        viewModel.applyRirToAllLogs(4)
        composeRule.waitUntilIdle {
            viewModel.state.value.detail!!.exercises.single().sets.first().log?.rir == 4
        }
        assertEquals(4, database.workoutDao().getSetLog(setId)?.rir)

        // Pulsar de nuevo el tick desmarca la serie como hecha.
        composeRule.onAllNodesWithContentDescription("Completar serie")[0].performScrollTo().performClick()
        composeRule.waitUntilIdle {
            viewModel.state.value.detail!!.exercises.single().sets.first().log?.completed == false
        }
        assertFalse(database.workoutDao().getSetLog(setId)?.completed == true)
        composeRule.onAllNodesWithContentDescription("Completar serie")[0].performScrollTo().performClick()
        composeRule.waitUntilIdle {
            viewModel.state.value.detail!!.exercises.single().sets.first().log?.completed == true
        }

        composeRule.onAllNodesWithContentDescription("Opciones de la serie")[0].performClick()
        composeRule.waitUntilIdle { composeRule.onAllNodesWithContentDescription("Opciones de la serie").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tipo de serie").assertExists()
        composeRule.onNodeWithText("Al fallo").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Listo").performScrollTo().performClick()
        composeRule.waitUntilIdle {
            viewModel.state.value.detail!!.exercises.single().sets.first().set.setType == SetType.FAILURE
        }

        composeRule.onNodeWithContentDescription("Lista de ejercicios").performClick()
        composeRule.waitUntilIdle { composeRule.onAllNodesWithText("Este entreno").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sesión ligera").performScrollTo().performClick()
        composeRule.waitUntilIdle { viewModel.state.value.detail?.session?.isLight == true }
    }

    @Test
    fun defaultTargetRirAppliesToUnspecifiedWorkoutSet() = runBlocking<Unit> {
        preferences.setDefaultTargetRir(4)
        seedBenchExercise(database)
        val planId = plans.createPlan("Push RIR", null, ScheduleType.FIXED_WEEKDAYS)
        val sessionId = plans.addSession(planId, "Pecho", SessionType.STRENGTH)
        val planExerciseId = plans.addExerciseToSession(sessionId, "ex1")
        val planExercise = plans.getPlanExercises(sessionId).single().copy(restSec = 0)
        plans.updatePlanExercise(planExercise)
        assertNull(plans.getPlanSets(planExerciseId).first().targetRir)
        plans.setScheduleDay(planId, today.dayOfWeek.value, StepType.WORKOUT, sessionId)
        plans.setActivePlan(planId)

        val publicStats = PublicStatsSyncManager(
            context = context,
            database = database,
            workoutDao = database.workoutDao(),
            progressDao = database.progressDao(),
            preferences = preferences,
            socialRepository = NoopSocialRepository(),
            clock = clock,
        )
        val viewModel = WorkoutViewModel(
            workoutRepository = workouts,
            preferences = preferences,
            clock = clock,
            profileDao = database.profileDao(),
            publicStatsSyncManager = publicStats,
            taxonomy = Taxonomy(context),
            context = context,
        )

        composeRule.setContent {
            AppTheme {
                WorkoutScreen(onBack = {}, onDone = {}, viewModel = viewModel)
            }
        }
        composeRule.waitUntilIdle { viewModel.state.value.detail != null }
        composeRule.waitForIdle()

        val setData = viewModel.state.value.detail!!.exercises.single().sets.first()
        assertEquals(4, setData.set.targetRir)
        composeRule.onAllNodesWithContentDescription("Completar serie")[0].performScrollTo().performClick()
        composeRule.waitUntilIdle {
            viewModel.state.value.detail!!.exercises.single().sets.first().log?.completed == true
        }
        assertEquals(4, database.workoutDao().getSetLog(setData.set.id)?.rir)
    }

}
