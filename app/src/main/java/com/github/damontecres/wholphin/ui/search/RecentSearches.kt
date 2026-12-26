package com.github.damontecres.wholphin.ui.search

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.glassCapsule

/**
 * What this viewer looked for recently, as a row of capsules under the search field.
 *
 * The empty Search page is deliberately not a form: with nothing typed there is nothing to
 * search, so the page offers discovery instead. That is the right answer for someone who opened
 * Search to be shown something, and the wrong answer for someone who wants the show they looked
 * up yesterday and has to type its name again on a D-pad. History is the missing half.
 *
 * Drawn above the discovery shelf because it belongs to the viewer rather than to the catalogue:
 * personal, newest first, and one press away from the field it was typed into.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecentSearches(
    searches: List<String>,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * The newest query's chip, so the page can route D-pad down from the field straight to it.
     *
     * Without an explicit target, focus search picks the geometrically nearest chip below the
     * field — which is "Clear", sitting at the end of the row. One press of down then one of
     * select would wipe the history the viewer was reaching for.
     */
    firstChipFocusRequester: FocusRequester? = null,
    /** Routes Up from any chip back to the search field above. */
    upFocusRequester: FocusRequester? = null,
) {
    // Nothing to remember yet is the common first-run state, and a heading over an empty row
    // would be the first thing a new viewer saw on Search.
    if (searches.isEmpty()) return

    val glass = LocalLiquidGlass.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp),
    ) {
        Text(
            text = stringResource(R.string.recent_searches),
            style = if (glass) GlassType.sectionLabel else MaterialTheme.typography.labelMedium,
            color =
                when {
                    glass -> Color.White.copy(alpha = 0.55f)
                    LocalMaterialExpressive.current -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> Color.White.copy(alpha = 0.55f)
                },
            modifier = Modifier.padding(bottom = 10.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            // Two rows at most: history is a shortcut, not a page of its own, and the discovery
            // shelf below has to keep its place.
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
        ) {
            searches.forEachIndexed { index, search ->
                RecentSearchChip(
                    text = search,
                    onClick = { onSelect(search) },
                    modifier =
                        (if (index == 0 && firstChipFocusRequester != null) {
                            Modifier.focusRequester(firstChipFocusRequester)
                        } else {
                            Modifier
                        }).then(
                            if (upFocusRequester != null) {
                                Modifier.focusProperties { up = upFocusRequester }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
            RecentSearchChip(
                text = stringResource(R.string.clear_recent_searches),
                onClick = onClear,
                muted = true,
                modifier =
                    if (upFocusRequester != null) {
                        Modifier.focusProperties { up = upFocusRequester }
                    } else {
                        Modifier
                    },
            )
        }
    }
}

/**
 * One remembered query: a capsule of the bar's own material.
 *
 * The label is the whole control, like the bar's destination pills — a leading glyph costs about
 * 25dp of a row that already has six entries in it. Focus lights the glass itself (a hotter rim
 * and a white wash) rather than drawing an outline around it, which is the same signal every
 * other control on the material uses.
 */
@Composable
private fun RecentSearchChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
) {
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier =
            Modifier
                .height(GlassTokens.chipHeight)
                .glassCapsule(
                    highlight = { if (focused) GlassTokens.focusHighlight else null },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            // The focus requester belongs on the clickable Surface, not the wrapping capsule:
            // a requester on a non-focusable parent cannot take focus, so Down from the search
            // field left focus on the field instead of landing on the newest recent search.
            shape = ClickableSurfaceDefaults.shape(chipShape),
            colors =
                if (glass) {
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White.copy(alpha = if (muted) 0.62f else 0.94f),
                        // Focus is the bar's language, not a wash: the focused pill is white with
                        // dark type. A translucent lift alone sat too close to the unfocused
                        // chip to read from a sofa, and a focused chip has to be unmistakable or
                        // selecting one feels like a guess.
                        focusedContainerColor = Color.White,
                        focusedContentColor = Color.Black,
                        pressedContainerColor = Color.White.copy(alpha = 0.86f),
                        pressedContentColor = Color.Black,
                    )
                } else {
                    ClickableSurfaceDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Expressive uses the tonal accent focus fill, matching Button:
                        // clearly brighter than the dim idle chip on every theme. Classic keeps
                        // the original onSurface / inverseOnSurface pair.
                        focusedContainerColor =
                            if (expressive) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        focusedContentColor =
                            if (expressive) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.inverseOnSurface
                            },
                        pressedContainerColor =
                            if (expressive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        pressedContentColor =
                            if (expressive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.inverseOnSurface
                            },
                    )
                },
            scale =
                if (expressive) {
                    // Expressive gets the spring scale below instead of the built-in tween.
                    ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
                } else if (glass) {
                    ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
                } else {
                    ClickableSurfaceDefaults.scale(focusedScale = 1f)
                },
            glow =
                ClickableSurfaceDefaults.glow(
                    glow = Glow.None,
                    focusedGlow = Glow.None,
                    pressedGlow = Glow.None,
                ),
            border = ClickableSurfaceDefaults.border(border = Border.None, focusedBorder = Border.None),
            // Height only. A `fillMaxSize` surface inside a Box sizes itself to the row's whole
            // width, which turned every chip into a full-width bar; the capsule has to hug its
            // label the way a pill does.
            modifier =
                modifier
                    .fillMaxHeight()
                    .then(
                        if (expressive) {
                            Modifier.expressiveScale(
                                interactionSource = interactionSource,
                                focusedScale = 1.06f,
                                pressedScale = 0.95f,
                            )
                        } else {
                            Modifier
                        },
                    ).phoneTouchClick(onClick = onClick),
        ) {
            // A tv Material surface measures its slot at natural size and pins it top-left, so
            // the label centres itself inside the capsule.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxHeight(),
            ) {
                Text(
                    text = text,
                    style = if (glass) GlassType.chip else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier.padding(
                            horizontal = GlassTokens.chipPadding,
                        ),
                )
            }
        }
    }
}

private val chipShape = GlassTokens.barShape
