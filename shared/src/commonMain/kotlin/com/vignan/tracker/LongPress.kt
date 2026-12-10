package com.vignan.tracker

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics

/**
 * Long press anywhere on a hero, including on its own tap targets (flip card,
 * copy button). Watches the Initial pass so children cannot swallow the press,
 * and eats the release afterwards so they do not also click.
 */
@Composable
internal fun Modifier.onHeroLongPress(onLongPress: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val action by rememberUpdatedState(onLongPress)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Returns on lift or drag; times out (null) only when the finger stays put.
            val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                do {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                } while (
                    change != null && change.pressed && !change.isConsumed &&
                    (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                )
            }
            if (cancelled == null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                action()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }.semantics {
        onLongClick("Change profile style") {
            action()
            true
        }
    }
}
