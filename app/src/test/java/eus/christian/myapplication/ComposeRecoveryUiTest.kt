package eus.christian.myapplication

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.media.MuscleMapAssets
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.data.repository.RecoveryRepositoryImpl
import eus.christian.myapplication.feature.recovery.RecoveryScreen
import eus.christian.myapplication.feature.recovery.RecoveryViewModel
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class ComposeRecoveryUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: RecoveryRepositoryImpl
    private lateinit var viewModel: RecoveryViewModel
    private lateinit var preferences: eus.christian.myapplication.core.datastore.AppPreferences
    private val today = LocalDate.of(2026, 12, 18)
    private val clock = FixedClock(Instant.parse("2026-12-18T12:00:00Z"), today)

    @Before
    fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = defaultTestPreferences(context)
        preferences.setCheckinReminderEnabled(false)
        preferences.setSoundEnabled(false)
        preferences.setHapticsEnabled(false)
        repository = RecoveryRepositoryImpl(
            database = database,
            recoveryDao = database.recoveryDao(),
            workoutDao = database.workoutDao(),
            exerciseDao = database.exerciseDao(),
            taxonomy = Taxonomy(context),
            profileDao = database.profileDao(),
            preferences = preferences,
        )
        viewModel = RecoveryViewModel(
            repository = repository,
            muscleMapAssets = MuscleMapAssets(context),
            taxonomy = Taxonomy(context),
            profileDao = database.profileDao(),
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun mapSelectionSideSwitchAndCheckinFlow() = runBlocking<Unit> {
        composeRule.setContent {
            AppTheme {
                RecoveryScreen(viewModel = viewModel)
            }
        }
        composeRule.waitUntilIdle {
            !viewModel.state.value.loading && viewModel.state.value.bodyAsset != null
        }
        composeRule.waitForIdle()
        assertEquals("abs", viewModel.state.value.selectedMuscleId)

        val mapDescription = context.getString(R.string.recovery_map_description)
        composeRule.onNodeWithContentDescription(mapDescription)
            .performTouchInput { click(percentOffset(0.408f, 0.176f)) }
        composeRule.waitUntilIdle {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value.selectedMuscleId != "abs"
        }
        val selectedByMap = viewModel.state.value.selectedMuscleId
        assertNotEquals("abs", selectedByMap)
        assertTrue(selectedByMap in setOf("chest", "upper-chest", "lower-chest"))

        composeRule.onAllNodesWithText("Espalda")[0].performClick()
        composeRule.waitUntilIdle { viewModel.state.value.side == "back" }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Empezar check-in")
            .performScrollTo()
            .performClick()
        composeRule.waitUntilIdle { viewModel.state.value.checkin != null }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Check-in de recuperación").assertExists()
        composeRule.onNodeWithText(context.getString(R.string.recovery_checkin_algorithm_notice)).assertExists()

        composeRule.onAllNodesWithText("No cuadra")[0].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Porcentaje de recuperación percibida").assertExists()
        composeRule.onAllNodesWithText(context.getString(R.string.recovery_checkin_reason_informative))[0]
            .performScrollTo()
            .assertExists()
        composeRule.onAllNodesWithText(context.getString(R.string.recovery_checkin_reason_calibrates))[0]
            .performScrollTo()
            .assertExists()
        composeRule.onAllNodesWithText("Estrés")[0].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(context.getString(R.string.recovery_checkin_reason_explains))[0]
            .performScrollTo()
            .assertExists()
        composeRule.onNodeWithText("Guardar").performClick()
        composeRule.waitUntilIdle { viewModel.state.value.checkin == null }
        composeRule.waitForIdle()

        val checkins = database.recoveryDao().getCheckinsForDate(today)
        assertEquals(69, checkins.size)
        val chestIds = listOf("chest", "upper-chest", "lower-chest", "pectoralis-minor")
        assertTrue(chestIds.all { id -> checkins.first { it.muscleId == id }.isAccurate == false })
        assertFalse(checkins.first { it.muscleId == "biceps" }.isAccurate == false)
        assertTrue(checkins.any { it.muscleId == "biceps-long-head" })
        assertTrue(checkins.any { it.muscleId == "latissimus-dorsi" })
        assertTrue(checkins.any { it.muscleId == "psoas-major" })
        assertTrue(checkins.none { it.muscleId == "feet" })
        assertTrue(checkins.none { it.muscleId == "knees" })
        assertTrue(checkins.none { it.muscleId == "ankles" })
        assertTrue(checkins.filter { it.muscleId !in chestIds }.all { it.isAccurate })
        assertTrue(chestIds.all { id -> checkins.first { it.muscleId == id }.reasonCode?.name == "STRESS" })
        assertEquals(true, viewModel.state.value.overview!!.checkedToday.containsAll(chestIds))
        assertEquals(null, database.recoveryDao().getCalibration("chest"))

        composeRule.onNodeWithText("Historial de check-ins")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Editar")[0].assertExists()
        composeRule.onAllNodesWithText("Eliminar")[0].assertExists()
    }

    @Test
    fun sliderCustomPerceivedPercentageIsSavedForGroup() = runBlocking<Unit> {
        composeRule.setContent {
            AppTheme {
                RecoveryScreen(viewModel = viewModel)
            }
        }
        composeRule.waitUntilIdle {
            !viewModel.state.value.loading && viewModel.state.value.bodyAsset != null
        }
        composeRule.waitForIdle()
        viewModel.selectMuscle("chest")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Empezar check-in")
            .performScrollTo()
            .performClick()
        composeRule.waitUntilIdle { viewModel.state.value.checkin != null }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("No cuadra")[0].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Porcentaje de recuperación percibida").assertExists()
        viewModel.setGroupPerceivedPercent("chest", 37)
        composeRule.waitForIdle()
        val group = viewModel.state.value.checkin!!.groups.first { it.groupId == "chest" }
        assertEquals(37, group.perceivedPercent)
        viewModel.confirmCheckin()
        composeRule.waitUntilIdle { viewModel.state.value.checkin == null }
        composeRule.waitForIdle()

        val chestIds = listOf("chest", "upper-chest", "lower-chest", "pectoralis-minor")
        val checkins = database.recoveryDao().getCheckinsForDate(today)
        chestIds.forEach { id ->
            val checkin = checkins.first { it.muscleId == id }
            assertFalse(checkin.isAccurate)
            assertEquals(37.0, checkin.perceivedRecovery!!, 0.001)
        }
        assertTrue(checkins.first { it.muscleId == "biceps" }.isAccurate)
    }

}
