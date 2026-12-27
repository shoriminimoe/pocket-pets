package com.pocketpets.app.ui.haptics

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GameHapticsTest {
    @Test fun `the switch decides at every vibration`() {
        val felt = mutableListOf<HapticFeedbackType>()
        var on = false
        val haptics =
            GameHaptics(
                isOn = { on },
                out =
                    object : HapticFeedback {
                        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                            felt += hapticFeedbackType
                        }
                    },
            )
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        assertThat(felt).isEmpty()
        on = true
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        assertThat(felt).containsExactly(HapticFeedbackType.ContextClick)
        on = false
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        assertThat(felt).hasSize(1)
    }
}
