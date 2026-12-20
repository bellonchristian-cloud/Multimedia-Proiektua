package eus.christian.myapplication.core.designsystem.feedback

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role

val LocalSoundFeedbackEnabled = staticCompositionLocalOf { true }
val LocalHapticFeedbackEnabled = staticCompositionLocalOf { true }

enum class UiSound { CLICK, SELECTION, START, COMPLETE }

class UiFeedback(private val action: (UiSound) -> Unit) {
    operator fun invoke(kind: UiSound = UiSound.CLICK) = action(kind)
}

@Composable
fun rememberFeedback(): UiFeedback {
    val context = LocalContext.current
    val view = LocalView.current
    val sound = LocalSoundFeedbackEnabled.current
    val haptics = LocalHapticFeedbackEnabled.current
    return remember(context, view, sound, haptics) {
        if (sound) AppSoundPlayer.preload(context)
        UiFeedback { kind ->
            if (sound) AppSoundPlayer.play(context, kind)
            if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}

@Composable
fun Modifier.feedbackClick(
    enabled: Boolean = true,
    role: Role? = null,
    sound: UiSound = UiSound.CLICK,
    onClick: () -> Unit,
): Modifier {
    val feedback = rememberFeedback()
    return this.clickable(enabled = enabled, role = role) {
        feedback(sound)
        onClick()
    }
}
