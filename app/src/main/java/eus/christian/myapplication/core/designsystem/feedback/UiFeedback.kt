package eus.christian.myapplication.core.designsystem.feedback

import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role

val LocalSoundFeedbackEnabled = staticCompositionLocalOf { true }
val LocalHapticFeedbackEnabled = staticCompositionLocalOf { true }

class UiFeedback(private val action: () -> Unit) {
    operator fun invoke() = action()
}

@Composable
fun rememberFeedback(): UiFeedback {
    val view = LocalView.current
    val sound = LocalSoundFeedbackEnabled.current
    val haptics = LocalHapticFeedbackEnabled.current
    return remember(view, sound, haptics) {
        UiFeedback {
            if (sound) view.playSoundEffect(SoundEffectConstants.CLICK)
            if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}

@Composable
fun Modifier.feedbackClick(
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier {
    val feedback = rememberFeedback()
    return this.clickable(enabled = enabled, role = role) {
        feedback()
        onClick()
    }
}
