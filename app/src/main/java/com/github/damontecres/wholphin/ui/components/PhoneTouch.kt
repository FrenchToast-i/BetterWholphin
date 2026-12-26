package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration

/** True on a hand-held screen (smallest width below 600dp); false on a television. */
@Composable
fun isPhoneLayout(): Boolean = LocalConfiguration.current.smallestScreenWidthDp < 600

/**
 * Adds tap and long-press handling on phones to a component that only listens for D-pad input on
 * Android TV. Outside phone layout this is a no-op, so the TV app behaves exactly as before.
 *
 * The event is observed in the Initial pass so a TV clickable that consumes pointer events without
 * acting on them cannot swallow the tap, while a drag still scrolls the surrounding list.
 */
@Composable
fun Modifier.phoneTouchClick(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    if (!isPhoneLayout()) return this
    return pointerInput(enabled, onLongClick, onClick) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var moved = false
            var up = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    moved = true
                    break
                }
                if (change.changedToUpIgnoreConsumed()) {
                    up = true
                    break
                }
            }
            if (!moved && up && enabled) {
                onClick()
            }
        }
    }
}

/**
 * Long-press aware variant kept for cards that open a context menu. Uses the same Initial-pass
 * observation as [phoneTouchClick].
 */
@Composable
fun Modifier.phoneTouchClickAndHold(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = this.phoneTouchClick(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
