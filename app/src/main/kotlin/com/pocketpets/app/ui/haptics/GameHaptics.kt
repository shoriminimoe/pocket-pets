package com.pocketpets.app.ui.haptics

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/** Passes vibrations on to [out] unless the player has switched them off. */
class GameHaptics(
    private val isOn: () -> Boolean,
    private val out: HapticFeedback,
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (isOn()) out.performHapticFeedback(hapticFeedbackType)
    }
}
