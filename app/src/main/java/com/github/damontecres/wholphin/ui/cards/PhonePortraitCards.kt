package com.github.damontecres.wholphin.ui.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.components.isPhonePortrait

/**
 * Height of a portrait poster card in a phone row or grid.
 *
 * Three 2:3 cards fit across the screen with the shell's 16dp side margins and the row's 16dp
 * gaps; on a narrower screen the height shrinks so the third card still fits. TV and phone
 * landscape keep the size their caller asked for.
 */
@Composable
internal fun phonePortraitCardHeight(): Dp {
    val configuration = LocalConfiguration.current
    val available = (configuration.screenWidthDp.dp - 64.dp).coerceAtLeast(150.dp)
    return (available / 3 * 1.5f).coerceAtMost(Cards.height2x3)
}

/** The 2:3 geometry a row or grid card uses on a phone in portrait. */
@Composable
internal fun phonePortraitCardSize(
    height: Dp,
    aspectRatio: Float,
): Pair<Dp, Float> =
    if (isPhonePortrait()) {
        phonePortraitCardHeight() to AspectRatios.TALL
    } else {
        height to aspectRatio
    }
