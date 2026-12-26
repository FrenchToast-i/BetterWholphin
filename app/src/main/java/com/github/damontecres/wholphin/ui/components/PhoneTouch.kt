package com.github.damontecres.wholphin.ui.components

import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * True on a hand-held screen (smallest width below 600dp) in a non-television UI; false on a
 * television. A 1080p Android TV is 540dp wide, so width alone would also catch the TV app.
 */
@Composable
fun isPhoneLayout(): Boolean {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    return remember(configuration.smallestScreenWidthDp, configuration.uiMode) {
        configuration.smallestScreenWidthDp < 600 &&
            (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) !=
            Configuration.UI_MODE_TYPE_TELEVISION &&
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
}

/**
 * Adds tap handling on phones to a component that only listens for D-pad input on Android TV.
 * Outside phone layout this is a no-op, so the TV app behaves exactly as before.
 *
 * The event is observed in the Initial pass so a TV clickable that consumes pointer events without
 * acting on them cannot swallow the tap, while a drag still scrolls the surrounding list. The
 * callbacks are read through rememberUpdatedState so a recomposition during the press (for
 * example the card's pressed-interaction state) does not restart the gesture detector.
 */
@Composable
fun Modifier.phoneTouchClick(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    if (!isPhoneLayout()) return this
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val pressed = remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    return this
        .focusRequester(focusRequester)
        .drawWithContent {
            drawContent()
            if (pressed.value) {
                drawRect(Color.White.copy(alpha = 0.14f))
            }
        }
        .pointerInput(enabled) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            pressed.value = true
            try {
            val longClick = currentOnLongClick
            var moved = false
            var up = false
            if (longClick == null) {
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
                    runCatching { focusRequester.requestFocus() }
                    currentOnClick()
                }
            } else {
                var longFired = false
                val result =
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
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
                        if (moved) {
                            "moved"
                        } else if (up) {
                            "up"
                        } else {
                            null
                        }
                    }
                if (result == null && !moved && !up) {
                    longFired = true
                    if (enabled) longClick()
                    // Wait for release and consume it so the enclosing TV Surface does not
                    // also fire its normal click after the long press.
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            change.consume()
                            break
                        }
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            break
                        }
                    }
                } else if (!longFired && !moved && up && result == "up" && enabled) {
                    runCatching { focusRequester.requestFocus() }
                    currentOnClick()
                }
            }
            } finally {
                pressed.value = false
            }
        }
    }
}

/**
 * Keeps a TV dialog's fixed width on television, and shrinks it to fit a phone in portrait.
 */
@Composable
fun Modifier.phoneDialogWidth(max: Dp): Modifier =
    if (isPhoneLayout()) this.fillMaxWidth(0.94f) else this.width(max)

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
