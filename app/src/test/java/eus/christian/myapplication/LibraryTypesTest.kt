package eus.christian.myapplication

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.database.AppDatabase
import eus.christian.myapplication.core.database.entity.ExerciseEntity
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.util.Taxonomy
import eus.christian.myapplication.domain.model.ExerciseType
import eus.christian.myapplication.feature.exercises.LibraryScreen
import eus.christian.myapplication.feature.exercises.LibraryViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class LibraryTypesTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setUp() = runBlocking<Unit> {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        database.exerciseDao().upsertAll(
            listOf(
                ExerciseEntity(
                    id = "str1",
                    nameOriginal = "barbell bench press",
                    category = "chest",
                    bodyPart = "chest",
                    equipment = "barbell",
                    target = "pectorals",
                ),
                ExerciseEntity(
                    id = "car1",
                    nameOriginal = "cardio run",
                    category = "cardio",
                    bodyPart = "cardio",
                    equipment = "body weight",
                    target = "cardiovascular system",
                    isCardio = true,
                ),
                ExerciseEntity(
                    id = "st1",
                    nameOriginal = "hamstring stretch",
                    category = "upper legs",
                    bodyPart = "upper legs",
                    equipment = "body weight",
                    target = "hamstrings",
                    isStretch = true,
                ),
                ExerciseEntity(
                    id = "iso1",
                    nameOriginal = "plank",
                    category = "waist",
                    bodyPart = "waist",
                    equipment = "body weight",
                    target = "abs",
                    isIsometric = true,
                ),
            ),
        )
        viewModel = LibraryViewModel(database.exerciseDao(), Taxonomy(context))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun typeFilterSeparatesStrengthIsometricCardioAndStretch() {
        composeRule.setContent {
            AppTheme {
                LibraryScreen(viewModel = viewModel)
            }
        }
        composeRule.waitUntilIdle(10_000) {
            !viewModel.state.value.loading && viewModel.state.value.totalCount == 4
        }
        assertEquals(ExerciseType.STRENGTH, viewModel.state.value.exerciseType)
        assertEquals(listOf("str1"), viewModel.state.value.rows.map { it.row.exercise.id })
        composeRule.onNodeWithText("barbell bench press").assertExists()
        composeRule.onNodeWithText("hamstring stretch").assertDoesNotExist()

        composeRule.onNodeWithText("Fuerza").performClick()
        composeRule.onNodeWithText("Isométrico").performClick()
        composeRule.waitUntilIdle(5_000) {
            viewModel.state.value.exerciseType == ExerciseType.ISOMETRIC &&
                viewModel.state.value.rows.map { it.row.exercise.id } == listOf("iso1")
        }
        composeRule.onNodeWithText("plank").assertExists()
        composeRule.onNodeWithText("barbell bench press").assertDoesNotExist()
        assertEquals(listOf("body weight"), viewModel.state.value.visibleEquipments)
        assertEquals(emptyList<String>(), viewModel.state.value.visibleMuscleEmphasisOptions)

        composeRule.onAllNodesWithText("Isométrico")[0].performClick()
        composeRule.onNodeWithText("Cardio").performClick()
        composeRule.waitUntilIdle(5_000) {
            viewModel.state.value.exerciseType == ExerciseType.CARDIO &&
                viewModel.state.value.rows.map { it.row.exercise.id } == listOf("car1")
        }

        composeRule.onNodeWithText("Cardio").performClick()
        composeRule.onNodeWithText("Estiramiento").performClick()
        composeRule.waitUntilIdle(5_000) {
            viewModel.state.value.exerciseType == ExerciseType.STRETCH &&
                viewModel.state.value.rows.map { it.row.exercise.id } == listOf("st1")
        }
        composeRule.onNodeWithText("hamstring stretch").assertExists()
        composeRule.onNodeWithText("barbell bench press").assertDoesNotExist()
        assertEquals(listOf("body weight"), viewModel.state.value.visibleEquipments)
        assertEquals(emptyList<String>(), viewModel.state.value.visibleMuscleEmphasisOptions)
    }
}
