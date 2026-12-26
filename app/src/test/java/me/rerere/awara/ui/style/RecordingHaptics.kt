package me.rerere.awara.ui.style

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/** 把每一次震动按顺序记到 [vibrations] 里。 */
class RecordingHaptics : HapticFeedback {
    val vibrations = mutableListOf<HapticFeedbackType>()

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        vibrations += hapticFeedbackType
    }
}
