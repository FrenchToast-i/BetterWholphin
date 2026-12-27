package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.components.TitleOrLogo
import com.github.damontecres.wholphin.ui.components.rememberLogoUrl
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.glassInteractive
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.theme.ChristmasMode
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import org.jellyfin.sdk.model.api.BaseItemKind
import com.github.damontecres.wholphin.ui.components.isPhoneLayout

/** The pane's own inset. Large enough that copy never crowds the corner radius. */
private val HeroInset = 24.dp

/**
 * The Apple TV-style header used by Liquid Glass mode.
 *
 * Everything about the focused title lives in one pane of glass: logo, metadata, synopsis, and
 * the two actions a viewer actually wants. On a TV that is important, because reaching a play
 * button otherwise means pressing right through a row of cards first.
 */
@Composable
fun GlassHomeHeader(
    item: BaseItem?,
    showLogo: Boolean,
    onPlay: (BaseItem) -> Unit,
    onDetails: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
    /** The season's line above the logo, or null the rest of the year. */
    greeting: String? = null,
) {
    val title =
        remember(item?.id) {
            when (item?.type) {
                BaseItemKind.EPISODE,
                BaseItemKind.SEASON,
                -> item.data.seriesName

                else -> item?.title
            }
        }
    // The season's line above the logo. It is the same greeting the home front panel says, from
    // the same resources, so a library page and Home cannot greet the viewer differently on one
    // evening.
    val seasonGreeting =
        if (greeting == null && LocalTheme.current == AppThemeColors.CHRISTMAS) {
            val season = remember { ChristmasMode.season(java.time.LocalDate.now()) }
            if (season != null) christmasGreeting(season) else null
        } else {
            greeting
        }
    val subtitle =
        remember(item?.id) {
            when (item?.type) {
                BaseItemKind.SEASON,
                BaseItemKind.EPISODE,
                -> item.name

                else -> null
            }
        }
    val logoImageUrl = rememberLogoUrl(item)
    val resumable = (item?.data?.userData?.playedPercentage ?: 0.0) > 0.0
    val playedPercent = item?.data?.userData?.playedPercentage ?: 0.0

    GlassPanel(
        // Fixed width and height rather than wrapped content: a pane that changes size as focus
        // moves across a shelf makes the whole page feel like it is reflowing under the D-pad.
        //
        // The height is the important number. A wrapped hero grew to nearly 330dp — more than
        // half a 540dp screen — and the first shelf could only show a clipped row of posters.
        // A TV hero is a masthead: title, one metadata line, two actions, and the artwork gets
        // the rest of the frame. 160dp is the tallest this content fits in; on the library's
        // Recommended tab the extra 18dp was exactly what pushed the Next Up row's posters past
        // the bottom edge, so the hero gave the shelf back the room.
        modifier =
            modifier
                .padding(bottom = 8.dp)
                .fillMaxWidth(if (isPhoneLayout()) 1f else 0.56f)
                .height(if (isPhoneLayout()) 196.dp else 160.dp),
        shape = RoundedCornerShape(GlassTokens.panelRadius),
        // A hero carries a title logo as well as copy, and a logo is drawn in its own colours:
        // clear glass over artwork of the same hue makes it vanish, so the hero is tinted where
        // every other content pane stays clear. Pale art still smokes through the copy scrim.
        tint = GlassTokens.heroTint,
        scrim = 1f,
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = HeroInset, vertical = 12.dp),
        ) {
            GlassHeroCopy(
                title = title,
                logoImageUrl = logoImageUrl,
                showLogo = showLogo,
                subtitle = subtitle,
                quickDetails = item?.ui?.quickDetails,
                timeRemaining = item?.timeRemainingOrRuntime,
                endsAt = item?.data?.endDate,
                playedPercent = playedPercent,
                item = item,
                resumable = resumable,
                onPlay = onPlay,
                onDetails = onDetails,
                greeting = seasonGreeting,
            )
        }
    }
}

/**
 * The hero's copy block, shared by the home hero and the library pages' hero.
 *
 * One function, so the season's greeting, the logo size, the resume rule and the two action
 * pills cannot drift into two different heroes on two pages.
 */
@Composable
internal fun GlassHeroCopy(
    title: String?,
    logoImageUrl: String?,
    showLogo: Boolean,
    subtitle: String?,
    quickDetails: com.github.damontecres.wholphin.data.model.QuickDetailsData?,
    timeRemaining: kotlin.time.Duration?,
    endsAt: org.jellyfin.sdk.model.DateTime?,
    playedPercent: Double,
    item: BaseItem?,
    resumable: Boolean,
    onPlay: (BaseItem) -> Unit,
    onDetails: (BaseItem) -> Unit,
    greeting: String? = null,
    /** The home page opens on its own lead, so its hero never takes the first focus. */
    takeFocus: Boolean = true,
    focusRequester: FocusRequester? = null,
) {
            if (greeting != null) {
        // The season, in the brass the Christmas theme reserves for it, sits directly
        // above the logo so the eye lands on it before the title of whatever plays next.
        Text(
            text = greeting,
            style = GlassType.sectionLabel,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
            TitleOrLogo(
                title = title,
                logoImageUrl = logoImageUrl,
                showLogo = showLogo,
                modifier = Modifier.fillMaxWidth(0.82f),
                // Bigger than it looks like it needs to be, because a logo image carries its own
                // transparent margin, and multi-line logos (three stacked lines is common) lose
                // their first line to sub-pixel thinning at small sizes. 44dp keeps a wordmark
                // readable at ten feet and still leaves the pane's centred content block loose
                // inside its 178dp.
                logoHeight = 44.dp,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = GlassType.tab,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            QuickDetails(
                details = item?.ui?.quickDetails,
                timeRemaining = item?.timeRemainingOrRuntime,
                endsAt = item?.data?.endDate,
                // The hero is identity, not a plan: the wall-clock end time belongs to the detail
                // page and the player. In a pane that is 56% of the page it was the clause that
                // fell off the end of the ellipsis — "8.4 ★ · Ends a…" — which reads as a
                // rendering fault rather than as a line that ends deliberately.
                showEndsAt = false,
                // The pane is a fixed 56% of the page, so a long line has to end in an ellipsis
                // inside it rather than run under the rounded corner: "S1E18 · Nov 4 · 26m ·
                // TV-Y" already nearly reaches the edge on an ordinary episode.
                oneLine = true,
                maxLines = if (com.github.damontecres.wholphin.ui.components.isPhoneLayout()) 2 else 1,
                textStyle =
                    if (com.github.damontecres.wholphin.ui.components.isPhoneLayout()) {
                        GlassType.meta.copy(
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 13.sp,
                        )
                    } else {
                        GlassType.meta.copy(color = Color.White.copy(alpha = 0.90f))
                    },
            )
            // Resume position, drawn as a thin rule rather than a chunky media bar so it reads
            // as part of the material instead of a widget dropped onto it.
            if (playedPercent > 0.0 && playedPercent < 99.0) {
                // Bounded, not full width: a rule spanning the whole pane reads as a divider
                // under the metadata rather than as a resume position.
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(0.34f)
                            .padding(top = 4.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.22f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((playedPercent / 100.0).toFloat().coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.92f)),
                    )
                }
            }
            if (item != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassActionButton(
                        text =
                            stringResource(
                                if (resumable) R.string.liquid_glass_resume else R.string.liquid_glass_play,
                            ),
                        icon = Icons.Default.PlayArrow,
                        primary = true,
                        onClick = { onPlay(item) },
                        modifier =
                            if (takeFocus && focusRequester != null) {
                                Modifier.focusRequester(focusRequester)
                            } else {
                                Modifier
                            },
                    )
                    GlassActionButton(
                        text = stringResource(R.string.liquid_glass_details),
                        icon = Icons.Default.Info,
                        primary = false,
                        onClick = { onDetails(item) },
                    )
                }
            }
}

/**
 * A pill button that reads as glass when idle and floods white when focused, which is the
 * clearest focus signal at ten feet.
 */
@Composable
internal fun GlassActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    primary: Boolean,
    modifier: Modifier = Modifier,
    contentHeight: androidx.compose.ui.unit.Dp = 40.dp,
    onLongClick: (() -> Unit)? = null,
) {
    // The secondary action is smoked glass rather than white frost: a 20% white fill disappears
    // onto a bright backdrop, which is exactly where a hero most often sits.
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    // In Glass the primary action reads as glass at rest and floods white when focused, the same
    // white-fill/dark-ink focus signal as every other glass control. A solid white idle fill used
    // to look almost identical to the focused state, so the hero gave no clear sign where focus
    // was; the 5% lift alone was too subtle at ten feet.
    val idleContainer =
        if (expressive) {
            if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
        } else if (glass) {
            if (primary) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.34f)
        } else if (primary) {
            Color.White.copy(alpha = 0.96f)
        } else {
            Color.Black.copy(alpha = 0.34f)
        }
    val idleContent =
        if (expressive) {
            if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        } else if (glass) {
            Color.White
        } else if (primary) {
            Color.Black
        } else {
            Color.White
        }
    val shape = if (expressive) ExpressiveTokens.pillShape else GlassTokens.barShape
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        modifier =
            modifier.then(
                when {
                    expressive ->
                        Modifier.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.buttonFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        )
                    glass ->
                        // The hero's actions move on the same glass springs as every other control:
                        // the lift overshoots a little, and a press sinks back with the inner shade.
                        Modifier.glassInteractive(
                            interactionSource = interactionSource,
                            shape = shape,
                            focusScale = 1.05f,
                            pressScale = 0.95f,
                        )
                    else -> Modifier
                },
            ).phoneTouchClick(onClick = onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = idleContainer,
                contentColor = idleContent,
                focusedContainerColor = if (expressive) MaterialTheme.colorScheme.secondary else Color.White,
                focusedContentColor = if (expressive) MaterialTheme.colorScheme.onSecondary else Color.Black,
                pressedContainerColor = if (expressive) MaterialTheme.colorScheme.primaryContainer else Color.White,
                pressedContentColor = if (expressive) MaterialTheme.colorScheme.onPrimaryContainer else Color.Black,
            ),
        scale =
            if (expressive || glass) {
                ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f)
            } else {
                ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
            },
        glow =
            ClickableSurfaceDefaults.glow(
                glow = Glow.None,
                focusedGlow = Glow.None,
                pressedGlow = Glow.None,
            ),
        // No border, idle or focused. A white outline around a pill is the same drawn-stroke
        // read as around a pane; focus is already unmistakable because the fill floods white
        // and the surface grows.
        border = ClickableSurfaceDefaults.border(),
    ) {
        // Fill the surface's height: the TV Surface pins content to the top-left rather than
        // centring it, which is enough to make a pill's label sit high.
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    // An explicit height, not fillMaxHeight: the Surface wraps its content, so
                    // filling the axis would size the pill to the whole panel.
                    .height(contentHeight)
                    .padding(
                        horizontal =
                            if (com.github.damontecres.wholphin.ui.components.isPhoneLayout()) {
                                18.dp
                            } else if (expressive) {
                                24.dp
                            } else {
                                22.dp
                            },
                    ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = if (expressive) MaterialTheme.typography.labelLarge else GlassType.button,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
