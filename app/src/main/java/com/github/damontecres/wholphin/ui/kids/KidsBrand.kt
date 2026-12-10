package com.github.damontecres.wholphin.ui.kids

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.github.damontecres.wholphin.R

/**
 * The PBS KIDS palette, taken from the public PBS KIDS style guide.
 *
 * These are the colours the app and the website use for their own chrome, so the page keeps the
 * same bright, high-contrast look instead of borrowing the app's dark theme.
 */
object PbsKids {
    val Blue = Color(0xFF2638C4)
    val Green = Color(0xFF99CF16)
    val Yellow = Color(0xFFF7E03B)
    val Pink = Color(0xFFE5296B)
    val Cyan = Color(0xFF2FC0EB)
    val Ink = Color(0xFF0F1E8C)
    val Orange = Color(0xFFF5B338)
    val OrangeDeep = Color(0xFFED712C)
}

/** PBS KIDS Headline: the chunky, rounded display face used for the app's headings. */
val PbsHeadline =
    FontFamily(
        Font(R.font.pbs_kids_headline, FontWeight.Normal),
        Font(R.font.pbs_kids_headline_bold, FontWeight.Bold),
    )

/** PBS Sans: the companion face for episode titles and running copy. */
val PbsSans =
    FontFamily(
        Font(R.font.pbs_sans_regular, FontWeight.Normal),
        Font(R.font.pbs_sans_bold, FontWeight.Bold),
    )
