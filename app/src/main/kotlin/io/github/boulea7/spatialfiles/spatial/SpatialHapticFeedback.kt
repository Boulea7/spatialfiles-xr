package io.github.boulea7.spatialfiles.spatial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.pico.spatial.ui.platform.ControllerHapticConfiguration
import com.pico.spatial.ui.platform.HandController
import com.pico.spatial.ui.platform.HandControllerHapticType
import com.pico.spatial.ui.platform.LocalHandControllerHaptic
import com.pico.spatial.ui.platform.SpatialHandControllerHaptic

/**
 * Enforces PICO Space Pro's "Zero Hover Buzz" ergonomics redline:
 * sets hover, default press, and step vibrations to [HandControllerHapticType.None]
 * so passive gaze or controller ray sweeps never cause motor fatigue.
 */
val ZeroHoverBuzzHapticConfiguration: ControllerHapticConfiguration =
    ControllerHapticConfiguration(
        hover = HandControllerHapticType.None,
        press = HandControllerHapticType.None,
        step = HandControllerHapticType.None,
        none = HandControllerHapticType.None,
    )

/**
 * Compose-facing 50-500 Hz broadband LRA haptic feedback helper built on
 * PICO Spatial SDK 6.3.4's [LocalHandControllerHaptic].
 * Invoke ONLY on deliberate pinch/button commits — never on hover.
 */
class SpatialHapticFeedback(
    private val platformHaptic: SpatialHandControllerHaptic,
) {
    fun commitPinch() {
        pulse(level = 45, frequencyHz = 180, durationMs = 18, hand = HandController.Right)
    }

    fun confirmSelection() {
        pulse(level = 32, frequencyHz = 220, durationMs = 14, hand = HandController.Right)
    }

    fun destructiveConfirm() {
        pulse(level = 68, frequencyHz = 120, durationMs = 28, hand = HandController.Right)
    }

    fun pulse(
        level: Int = 45,
        frequencyHz: Int = 180,
        durationMs: Int = 18,
        hand: HandController = HandController.Right,
    ) {
        val customType = HandControllerHapticType.custom(
            level = level.coerceIn(0, 100),
            frequency = frequencyHz.coerceIn(50, 500),
            duration = durationMs.coerceIn(5, 200),
        ).coerceToValidRange()

        try {
            platformHaptic.feedback(customType, hand)
        } catch (_: Throwable) {
            // Gracefully no-op on non-headset preview environments.
        }
    }
}

/**
 * Remembers a [SpatialHapticFeedback] bound to PICO OS 6's [LocalHandControllerHaptic].
 */
@Composable
fun rememberSpatialHapticFeedback(): SpatialHapticFeedback {
    val platformHaptic = LocalHandControllerHaptic.current
    return remember(platformHaptic) { SpatialHapticFeedback(platformHaptic) }
}
