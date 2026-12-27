package com.github.damontecres.wholphin.ui.theme

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The phone shell's single measurement set.
 *
 * A phone page is laid out between a compact top app bar and a bottom navigation bar, with one
 * side margin shared by the shell, the bars, home shelves, grids and detail headers. The TV app
 * keeps its own tokens in [GlassTokens] and [WholphinSpace]; these are used only when
 * [com.github.damontecres.wholphin.ui.components.isPhoneLayout] is true.
 */
object PhoneTokens {
    /** Left and right page margin on a phone. */
    val side = 16.dp

    /** Vertical and horizontal gap between phone blocks. */
    val gap = 12.dp

    /** Height of the compact top app bar below the status bar. */
    val topBarHeight = 56.dp

    /** Height of the bottom navigation bar above the system navigation bar. */
    val bottomBarHeight = 68.dp

    /** The bottom bar is shorter in landscape so the page keeps more vertical room. */
    val bottomBarHeightLandscape = 60.dp

    /** Row height inside the phone library sheet. */
    val rowHeight = 52.dp

    val sheetCorner = 24.dp
}

/**
 * Phone type scale.
 *
 * A phone is read at arm's length and was previously drawn with the TV's type scaled down 18%
 * (`fontScale * 0.82`), which turned 13sp captions into ~10.7sp. These are the roles the phone
 * chrome uses; page copy keeps its design-system role at the device's real font scale.
 */
object PhoneType {
    private fun style(
        size: Int,
        weight: FontWeight,
        lineHeight: Int = (size * 1.25f).toInt(),
    ): TextStyle =
        TextStyle(
            fontFamily = InterFamily,
            fontSize = size.sp,
            fontWeight = weight,
            lineHeight = lineHeight.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle =
                LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.None,
                ),
        )

    /** Title in the top app bar. */
    val topTitle = style(size = 20, weight = FontWeight.Bold, lineHeight = 24)

    /** Bottom navigation label. */
    val barLabel = style(size = 15, weight = FontWeight.Medium, lineHeight = 18)
    val barLabelSelected = style(size = 15, weight = FontWeight.SemiBold, lineHeight = 18)

    /** Meta line, e.g. the clock in the top bar. */
    val meta = style(size = 14, weight = FontWeight.Medium, lineHeight = 18)

    /** Secondary caption. Never below 12sp. */
    val caption = style(size = 12, weight = FontWeight.Normal, lineHeight = 16)

    /** Title in the library sheet. */
    val sheetTitle = style(size = 22, weight = FontWeight.Bold, lineHeight = 26)

    /** One row in the library sheet. */
    val listTitle = style(size = 17, weight = FontWeight.Medium, lineHeight = 21)
}
