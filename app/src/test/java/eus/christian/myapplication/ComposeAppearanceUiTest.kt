package eus.christian.myapplication

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.domain.model.AppLanguage
import eus.christian.myapplication.domain.model.ThemeMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class ComposeAppearanceUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var preferences: eus.christian.myapplication.core.datastore.AppPreferences

    @Before
    fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        preferences = defaultTestPreferences(context)
        preferences.setLanguage(AppLanguage.SPANISH)
        preferences.setThemeMode(ThemeMode.SYSTEM)
    }

    @After
    fun tearDown() = runBlocking<Unit> {
        preferences.setLanguage(AppLanguage.SYSTEM)
        preferences.setThemeMode(ThemeMode.SYSTEM)
    }

    @Test
    fun themeChangeUpdatesComposedColorsInSpanish() {
        val themeMode = mutableStateOf(ThemeMode.LIGHT)
        composeRule.setContent {
            AppTheme(themeMode = themeMode.value) {
                val colors = LocalExtendedColors.current
                Column {
                    Text(stringResource(R.string.settings_title))
                    Text(stringResource(R.string.home_start_workout))
                    Text(if (colors.isDark) "dark-theme" else "light-theme")
                    Button(onClick = { themeMode.value = ThemeMode.DARK }) {
                        Text("Cambiar a oscuro")
                    }
                }
            }
        }
        composeRule.onNodeWithText("Ajustes").assertExists()
        composeRule.onNodeWithText("Empezar sesión").assertExists()
        composeRule.onNodeWithText("light-theme").assertExists()
        composeRule.onNodeWithText("Cambiar a oscuro").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("dark-theme").assertExists()
    }

    @Test
    @Config(qualifiers = "eu")
    fun basqueLocaleRendersBasqueStringsAndDarkPalette() {
        composeRule.setContent {
            AppTheme(themeMode = ThemeMode.AMOLED) {
                val colors = LocalExtendedColors.current
                Column {
                    Text(stringResource(R.string.settings_title))
                    Text(stringResource(R.string.home_start_workout))
                    Text(if (colors.isDark) "dark-theme" else "light-theme")
                }
            }
        }
        composeRule.onNodeWithText("Ezarpenak").assertExists()
        composeRule.onNodeWithText("Saioa hasi").assertExists()
        composeRule.onNodeWithText("dark-theme").assertExists()
    }

    @Test
    @Config(qualifiers = "en")
    fun englishLocaleRendersEnglishStrings() {
        composeRule.setContent {
            AppTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    Text(stringResource(R.string.settings_title))
                    Text(stringResource(R.string.home_start_workout))
                    Text(stringResource(R.string.nav_performance))
                    Text(stringResource(R.string.settings_language_english))
                }
            }
        }
        composeRule.onNodeWithText("Settings").assertExists()
        composeRule.onNodeWithText("Start session").assertExists()
        composeRule.onNodeWithText("Performance").assertExists()
        composeRule.onNodeWithText("English").assertExists()
    }

    @Test
    fun languagePreferenceSwitchBetweenLanguagesIsObservable() = runBlocking<Unit> {
        var observedLanguage: AppLanguage? = null
        composeRule.setContent {
            val language by preferences.language.collectAsState(initial = AppLanguage.SYSTEM)
            observedLanguage = language
            val scope = rememberCoroutineScope()
            Column {
                Text("lang=${language.name}")
                Button(onClick = { scope.launch { preferences.setLanguage(AppLanguage.BASQUE) } }) {
                    Text("to-eu")
                }
                Button(onClick = { scope.launch { preferences.setLanguage(AppLanguage.SPANISH) } }) {
                    Text("to-es")
                }
                Button(onClick = { scope.launch { preferences.setLanguage(AppLanguage.ENGLISH) } }) {
                    Text("to-en")
                }
            }
        }
        composeRule.waitUntilIdle { observedLanguage == AppLanguage.SPANISH }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("lang=SPANISH").assertExists()

        composeRule.onNodeWithText("to-eu").performClick()
        composeRule.waitUntilIdle { observedLanguage == AppLanguage.BASQUE }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("lang=BASQUE").assertExists()

        composeRule.onNodeWithText("to-en").performClick()
        composeRule.waitUntilIdle { observedLanguage == AppLanguage.ENGLISH }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("lang=ENGLISH").assertExists()

        composeRule.onNodeWithText("to-es").performClick()
        composeRule.waitUntilIdle { observedLanguage == AppLanguage.SPANISH }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("lang=SPANISH").assertExists()
    }
}
