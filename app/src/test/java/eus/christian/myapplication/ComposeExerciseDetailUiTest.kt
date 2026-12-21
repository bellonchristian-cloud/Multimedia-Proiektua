package eus.christian.myapplication

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.feature.exercises.ExerciseDetailScreen
import eus.christian.myapplication.feature.exercises.ExerciseDetailViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class ComposeExerciseDetailUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var preferences: eus.christian.myapplication.core.datastore.AppPreferences

    @Before
    fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = defaultTestPreferences(context)
        preferences.setDefaultTargetRir(3)
        seedBenchExercise(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun setsExerciseSpecificRirFromDetailScreen() = runBlocking<Unit> {
        val viewModel = ExerciseDetailViewModel(
            exerciseDao = database.exerciseDao(),
            workoutDao = database.workoutDao(),
            profileDao = database.profileDao(),
            taxonomy = Taxonomy(context),
            preferences = preferences,
            savedStateHandle = SavedStateHandle(mapOf("exerciseId" to "ex1")),
        )
        composeRule.setContent {
            AppTheme {
                ExerciseDetailScreen(onBack = {}, viewModel = viewModel)
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            !viewModel.state.value.loading && viewModel.state.value.exercise != null
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("RIR ESPECÍFICO DEL EJERCICIO").performScrollTo().assertExists()
        composeRule.onNodeWithText("RIR 3").performScrollTo().assertExists()

        composeRule.onAllNodesWithText("Editar")[1].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+").performClick()
        composeRule.onNodeWithText("Guardar").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value.rirOverride == 4
        }
        composeRule.waitForIdle()
        assertEquals(4, preferences.exerciseRirOverrides.first()["ex1"])
        composeRule.onNodeWithText("RIR 4").performScrollTo().assertExists()

        // Volver al predeterminado elimina la sobrescritura del ejercicio.
        composeRule.onAllNodesWithText("Editar")[1].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Predeterminado (RIR 3)").performClick()
        composeRule.onNodeWithText("Guardar").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value.rirOverride == null
        }
        composeRule.waitForIdle()
        assertNull(preferences.exerciseRirOverrides.first()["ex1"])
    }
}
