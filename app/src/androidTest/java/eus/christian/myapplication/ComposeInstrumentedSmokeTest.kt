package eus.christian.myapplication

import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComposeInstrumentedSmokeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersLocalizedStringInsideAppTheme() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expected = context.getString(R.string.home_start_workout)
        composeRule.setContent {
            AppTheme {
                Text(stringResource(R.string.home_start_workout))
            }
        }
        composeRule.onNodeWithText(expected).assertExists()
    }
}
