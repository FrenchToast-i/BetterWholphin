package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.BuildConfig
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Incremented when the viewer taps the bottom tab they are already on, so the visible page can
 * scroll back to its top instead of reloading. Always 0 on television.
 */
val LocalPhoneTabReselect = compositionLocalOf { 0 }

/** Spring that drives the phone's press scale: quick, lightly under-damped. */
internal val PhonePressSpring =
    spring<Float>(dampingRatio = 0.7f, stiffness = 650f, visibilityThreshold = 0.001f)

/**
 * True only in the phone build. The TV build must never get phone layout or phone touch
 * behaviour, regardless of the screen size it runs on (a 1080p TV is 540dp wide).
 */
fun isPhoneLayout(): Boolean = BuildConfig.APPLICATION_ID.contains(".mobile")

/** True only in the phone build while the window is taller than it is wide (portrait). */
@Composable
fun isPhonePortrait(): Boolean {
    if (!isPhoneLayout()) return false
    val configuration = LocalConfiguration.current
    return configuration.screenHeightDp >= configuration.screenWidthDp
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
    pressScale: Float = 0.97f,
    onClick: () -> Unit,
): Modifier {
    if (!isPhoneLayout()) return this
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val pressed = remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val reduced = LocalReduceMotion.current
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed.value, reduced, pressScale) {
        val target = if (pressed.value) pressScale else 1f
        if (reduced) {
            scale.snapTo(1f)
        } else if (scale.value != target) {
            scale.animateTo(target, PhonePressSpring)
        }
    }
    return this
        .focusRequester(focusRequester)
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .drawWithContent {
            drawContent()
            // Soft animated press shade instead of a flat flash: it fades in with the press
            // spring and disappears with it, so a quick tap reads as a touch, not a blink.
            val progress = if (reduced) {
                if (pressed.value) 1f else 0f
            } else {
                ((1f - scale.value) / (1f - pressScale).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
            }
            if (progress > 0.01f) {
                drawRect(Color.White.copy(alpha = 0.08f * progress))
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
