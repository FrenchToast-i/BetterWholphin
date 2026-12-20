package com.github.damontecres.wholphin.ui.theme

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Shapes
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.drawBackdrop
import com.kashif_e.backdrop.effects.blur
import com.kashif_e.backdrop.effects.vibrancy
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.highlight.HighlightStyle
import com.kashif_e.backdrop.shadow.Shadow

/**
 * Whether the Liquid Glass interface is active.
 *
 * Provided once near the root of the app so every screen can opt into the glass look
 * without threading the preference through each composable.
 */
val LocalLiquidGlass = compositionLocalOf { false }

/**
 * The layer that glass surfaces sample from.
 *
 * A `null` backdrop means there is nothing to refract, so glass surfaces fall back to a
 * translucent tint. This happens on Android < 12 (no real-time blur) and for content that is
 * rendered outside the main shell, such as dialogs.
 */
val LocalGlassBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Whether the artwork behind the glass is itself bright.
 *
 * A clear pane carries white labels over a dark frame and disappears into a white one: the
 * material is the artwork, so the artwork decides whether type holds. Panes that carry copy
 * read this and take on a light smoke when the palette behind them is pale, which is the same
 * adjustment iOS makes between the clear and tinted variants of its materials.
 */
val LocalBackdropLight = compositionLocalOf { false }

/**
 * Mean luminance of the artwork behind the glass, 0–1. Zero means the frame is unknown or dark.
 *
 * Glass is transparent by design, which makes white type a bet on whatever happens to be behind
 * it. A boolean "pale" flag answers only the extreme case and leaves the middle unaddressed: a
 * mid-grey frame with detail in it passes for dark, takes no smoke, and the small copy on the
 * pane sits at the edge of legibility. The material therefore ramps its smoke with this number
 * instead of switching it on at a threshold.
 */
val LocalBackdropLuminance = compositionLocalOf { 0f }

/**
 * The shape scale for glass mode.
 *
 * Material's TV scale is nearly square: a focused settings row is a hard-edged block, and the
 * default `Surface` radius is small enough to read as a rectangle. Glass has no sharp corners, so
 * the whole scale is restated around the material's radii. Components that set their own shape
 * (panels, cards, pills) are unaffected; this is what catches the ones that do not.
 */
val GlassShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(30.dp),
    )

/**
 * Shared measurements for Liquid Glass mode.
 *
 * The numbers follow tvOS more than Material: generous corner radii, a tall tab bar, and airy
 * page insets. On a 1080p television these are pixels, so a 4dp change is visible from the sofa.
 */
object GlassTokens {
    /** Large chrome: hero, settings sheet, dialogs. */
    val panelRadius: Dp = 30.dp
    val panelShape: Shape = RoundedCornerShape(panelRadius)

    /** Media cards. Small enough to keep a grid dense, large enough to read as glass. */
    val cardRadius: Dp = 16.dp

    /**
     * The bar's rounded-square silhouette.
     *
     * A full pill turns the 50dp capsule into a lens cap: the two half-round ends meet in the
     * middle and the refraction band has no straight run to bend along. A rounded square keeps
     * clear flat faces on all four sides and corners the lens can gather light into, so the bar
     * visibly magnifies what is behind it instead of smearing it around a semicircle. 16dp on a
     * 50dp bar is the rounded-square sibling of ArchiveTune's liquid-glass bar capsule. Every
     * glass control shares this shape: bar capsules, the sub-tab strip, search field, search
     * icon capsules, recent-search chips, alphabet rail and glass buttons (`Button` defaults to
     * it in glass mode; small 32dp icon buttons clamp to a circle because 16dp is their half).
     */
    val barCorner: Dp = 16.dp
    val barShape: Shape = RoundedCornerShape(barCorner)

    /** A pill or chip seated inside a bar capsule (the selected destination, a sub-tab). */
    val barItemCorner: Dp = 12.dp
    val barItemShape: Shape = RoundedCornerShape(barItemCorner)

    /** Inset of page content and floating chrome from the screen edge. */
    val screenInset: Dp = 34.dp

    /**
     * Height of the floating top bar.
     *
     * One height for the whole row. The destinations capsule used to be the tall slab
     * ([pillHeight] + 16dp) with every other control 50dp beside it, which read as two ranks of
     * chrome that meant nothing: a library is not more important than search. The bar is a row of
     * equal capsules, so it measures like one.
     */
    val barHeight: Dp = 50.dp

    /** Inset of the top bar from the top edge. */
    val barTopInset: Dp = 20.dp

    /** Gap between the top bar and page content. */
    val barGap: Dp = 28.dp

    /** Space page content leaves at the top for the bar. */
    val contentTop: Dp = barTopInset + barHeight + barGap

    /** Height and horizontal padding of one tab inside the bar. */
    val pillHeight: Dp = 50.dp
    val pillPadding: Dp = 14.dp

    /**
     * A chip: one remembered query under the search field.
     *
     * Shorter than a bar pill because it sits in the page rather than in the chrome, and the row
     * it lives in has to leave room for the discovery shelf underneath it. The padding is wider
     * than a tab's so the query reads as a single object rather than as a button with a word in
     * it.
     */
    val chipHeight: Dp = 44.dp
    val chipPadding: Dp = 20.dp

    /** Width of the full-page search capsule. Wide enough to invite typing on a TV. */
    val searchWidth: Dp = 520.dp

    /** Gap between separate capsules in the bar. */
    val capsuleGap: Dp = 12.dp

    /**
     * A profile or server disc on the setup screens.
     *
     * tvOS profile pickers are small enough that four or five of them fit on one line under a
     * short title. The classic theme's 129dp disc is sized for a phone-shaped carousel; at that
     * size four profiles plus "Add User" overflow a sheet, which is exactly what happened.
     */
    val profileSize: Dp = 104.dp

    /** Space between profile discs, and between a disc and its label. */
    val profileGap: Dp = 18.dp
    val profileLabelGap: Dp = 10.dp

    /**
     * Backdrop blur, one of the material's own effects.
     *
     * Clear glass: 2dp keeps the artwork crisp behind the pane while taking the pixel noise off,
     * so the lens has real detail to bend. A heavier blur turns the material into a frosted
     * rectangle and hides the refraction.
     */
    val panelBlur: Dp = 2.dp

    /**
     * Lens strength: the material's `lens` effect.
     *
     * Glass is a lens: whatever sits behind a thick slab is magnified. This is the single most
     * important difference between liquid glass and a blurred rectangle — the artwork behind the
     * pane is larger than the artwork around it, and the bend reaches its maximum at the rim.
     *
     * `refractionHeight` is how far the edge bend reaches into the pane, `refractionAmount` the
     * peak displacement at the rim. Both are **positive magnitudes**: the library negates the
     * amount for the shader itself, so the pane samples inward and the artwork is pulled toward
     * the centre and enlarged rather than pushed off the edge. A zero or negative amount makes
     * `lens()` return early and silently draws no bend at all.
     *
     * The band has to stay well under half the pane's short side, or it stops being an edge and
     * turns the whole face into a magnifying glass that smears the copy sitting on it.
     */
    val refractionHeight: Dp = 28.dp
    val refractionAmount: Dp = 60.dp

    /**
     * The top bar's lens.
     *
     * The bar is the one surface a viewer reads the material from, so its lens is the strongest
     * in the app: the bend reaches 20dp in from every edge and displaces artwork behind the bar
     * by 48% of the short side at the rim (clamped by `liquidGlassRefractionAmount`). Paired with
     * the rounded-square shape, the four straight edges each carry a magnifying band and the flat
     * middle stays legible.
     */
    val barLensHeight: Dp = 20.dp
    const val BAR_LENS_AMOUNT = 0.48f

    /**
     * The selected pill's lens.
     *
     * ArchiveTune's SelectionLens only bends while it is pressed, which left the selected pill a
     * flat tinted chip at rest. Here the lens is always on at a base strength and deepens on press.
     */
    val selectionLensHeight: Dp = 14.dp
    val selectionLensAmount: Dp = 20.dp

    /**
     * A focused control's rim: lit hotter than the resting specular.
     *
     * Focus on a transparent control cannot be shown with a border (that is the stroked-rectangle
     * look the material is trying to avoid), so the glass itself brightens. Only focus overrides
     * the shared specular; at rest every surface — capsule, panel, dialog — takes the same
     * `rememberSukisuSpecularHighlight` rim as ArchiveTune's liquid glass bar.
     */
    val focusHighlight: Highlight
        get() =
            Highlight(
                width = 3.0.dp,
                blurRadius = 5.5.dp,
                alpha = 1f,
                style = HighlightStyle.Default(angle = 45f, falloff = 1.35f),
            )

    /** Opacity of the shared specular rim, identical on every resting glass surface. */
    const val SPECULAR_ALPHA = 0.75f

    /** Width and base alpha of the shared white rim on every resting glass surface. */
    val rimWidth: Dp = 1.5.dp
    const val rimAlpha = 0.32f

    /**
     * The hero is the one content pane that carries artwork of its own.
     *
     * A clear pane works for copy, because white type separates from any artwork behind it. A
     * title logo does not: it is drawn in its own colours, so over a frame of the same hue (a
     * Halloween special is literally orange on orange) the logo disappears into the glass and the
     * viewer has to read the small type underneath to know what they are looking at. A third of
     * black puts every logo on a neutral ground while leaving the refracted artwork legible.
     *
     * It stays below [copyTintOnLight], so pale art still smokes harder through the copy rule.
     */
    val heroTint = Color.Black.copy(alpha = 0.30f)

    /**
     * Smoke for a pane that carries copy when the frame behind it is pale.
     *
     * Clear glass over a white frame is a white pane, and white labels on it are not readable
     * from a sofa. The smoke is only added when the backdrop's own palette is light, so dark
     * artwork still gets a perfectly clear pane.
     *
     * The number accounts for the frost that sits on top of it: over near-white art, 52% black
     * plus the 2% white frost lands around 4:1 against white type (the frost alone would undo
     * part of the smoke), and the copy scrim adds more down the lower half. Weaker smoke looked
     * like a grey slab *and* left the small type at 2:1.
     */
    val copyTintOnLight = Color.Black.copy(alpha = 0.52f)

    /**
     * The luminance ramp for copy smoke.
     *
     * Below [SMOKE_START] the frame is dark enough that a clear pane is the right material and
     * white type reads. From there to [SMOKE_FULL] the smoke ramps to [copyTintOnLight]. The old
     * model jumped from nothing to 52% at 0.55, which left every busy mid-tone frame — the common
     * case for a television still — in the legibility gap the material was supposed to close.
     */
    const val SMOKE_START = 0.30f
    const val SMOKE_FULL = 0.72f

    /** How much of [copyTintOnLight] a frame of this luminance needs. */
    fun copySmoke(luminance: Float): Float =
        copyTintOnLight.alpha *
            ((luminance - SMOKE_START) / (SMOKE_FULL - SMOKE_START)).coerceIn(0f, 1f)

    /**
     * Frost: the faint milkiness of real glass.
     *
     * Note the direction — glass *adds* light. Tinting every pane toward black is what makes a
     * clear material read as smoked plastic; a couple of percent of white lifts the pane above
     * the artwork so it looks lit from within.
     */
    const val FROST = 0.02f

    /** Shadow that lifts a pane off the artwork behind it. Without it glass looks pasted on. */
    val panelElevation: Dp = 18.dp
    val islandElevation: Dp = 12.dp

    /**
     * A settings card: the inset group that holds related rows.
     *
     * iOS groups rows into one rounded container with hairline separators rather than drawing a
     * box around every switch. The fill is deliberately faint — the sheet already carries the
     * glass — so the group reads as a soft inset rather than a second material sitting on the
     * first.
     */
    val rowRadius: Dp = 18.dp
    const val ROW_FILL = 0.055f
    val rowDivider = Color.White.copy(alpha = 0.10f)

    /**
     * How far a settings row's content is inset from the card edge.
     *
     * The card bleeds to the sheet's inner edge; the text does not. Keeping the label one clear
     * inset inside the rounded corner is what makes a group of rows read as one object.
     */
    val rowInset: Dp = 18.dp

    /**
     * A dialog or a long-press menu.
     *
     * Menus are the material seen up close: they cover content instead of sitting in it, so they
     * take a little more body than a page panel (a light smoke that keeps white labels readable
     * over any artwork) and a higher lift, because they are the topmost layer of the interface.
     * The radius, the lens and the rim are the panel's, so a menu still reads as the same glass.
     *
     * The frost is above a content panel's and the tint is much darker: a menu covers a busy grid
     * of posters rather than sitting in a quiet page, and its labels have to hold over whatever is
     * underneath. The smoke is what keeps a title readable over a bright frame.
     */
    val dialogTint = Color.Black.copy(alpha = 0.52f)
    const val DIALOG_FROST = 0.05f
    val dialogElevation: Dp = 30.dp

    /**
     * The "nothing here" message on an empty grid.
     *
     * Unlike a pane that carries artwork of its own, this pill is the *only* copy on the page:
     * if it is unreadable there is no second place to look. It therefore keeps a fixed smoke
     * instead of following [copySmoke], so it holds white type over a bright frame and over a
     * dark one alike, while the backdrop still refracts through it.
     */
    val emptyStateTint = Color.Black.copy(alpha = 0.55f)

    /**
     * A setup sheet: the server and user screens, which float over the theme's ambient field
     * rather than over artwork. The pane keeps enough body for white type while the moving
     * ribbons and orbs still show through and refract.
     */
    val sheetTint = Color.Black.copy(alpha = 0.16f)
    const val SHEET_SCRIM = 0.34f

    /**
     * The playback controls' deck.
     *
     * The player surface is not part of the Compose layer, so there is nothing for a pane to
     * sample down there: this is the tinted fallback, deliberately lighter than a menu so the
     * picture still reads through it, with the copy scrim keeping the transport icons off the
     * brightest frames.
     */
    val playerTint = Color.Black.copy(alpha = 0.26f)
    const val PLAYER_SCRIM = 0.5f

    /**
     * Whether the device can actually render glass (real time blur needs Android 12+). The
     * backdrop library skips its own AGSL effects (lens, highlight) below Android 13 on its own;
     * the face paint and lift still apply.
     */
    val canBlur: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

/**
 * Draws this element as a pane of liquid glass over the backdrop captured by
 * [LocalGlassBackdrop].
 *
 * The material is the same optical chain as the bar capsules (`liquidGlassMaterial`, ArchiveTune's
 * Liquid Glass bar material), in the library's documented order:
 *  1. `vibrancy` pushes the colours of whatever is behind the pane,
 *  2. `blur` takes the pixel noise off the artwork while keeping it crisp,
 *  3. the shared `clearLens` bends that image along the rim with depth pull and chromatic
 *     dispersion (a prism fringe in the bend band), which is what makes the pane read as a slab
 *     of glass rather than a frosted rectangle,
 *  4. the shared specular `Highlight` lights the rim and the library's `Shadow` lifts the pane
 *     off the artwork.
 *
 * There is no extra colour grading, no gloss ramp, no inner shade and no custom shader: every
 * pane — hero, dialog, card surface, bar capsule — is the same substance under the same lighting
 * model; the only paint this adds is the face (tint, frost, copy scrim).
 *
 * On devices without real-time blur the same call degrades to a translucent pane with the same
 * paint, so the layout still reads as glass instead of turning into a clear window onto the
 * artwork.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = GlassTokens.panelShape,
    enabled: Boolean = LocalLiquidGlass.current,
    backdrop: Backdrop? = LocalGlassBackdrop.current,
    tint: Color = Color.Transparent,
    frost: Float = GlassTokens.FROST,
    elevation: Dp = GlassTokens.panelElevation,
    scrim: Float = 0f,
): Modifier {
    if (!enabled) return this

    val luminance = LocalBackdropLuminance.current
    val specular = rememberSukisuSpecularHighlight(-45f)
    // A pane that carries copy takes a smoke only when the frame behind it is pale, and only when
    // the caller has not already smoked it harder: a menu's 52% tint is dark enough for white
    // labels and must not be thinned down to a copy pane's 38%.
    //
    // A pane without copy still gets a light luminance veil, after SimpMusic's `drawGlassVeil`
    // (LiquidGlassContainer.kt, GPL-3.0): the glass darkens gently as the artwork behind it gets
    // brighter, so white labels hold on a bright frame while dark artwork stays completely clear.
    val smoke =
        if (scrim > 0f) {
            GlassTokens.copySmoke(luminance)
        } else {
            0.12f * ((luminance - 0.45f) / 0.35f).coerceIn(0f, 1f)
        }
    val surfaceTint =
        if (smoke > tint.alpha) {
            Color.Black.copy(alpha = smoke)
        } else {
            tint
        }

    if (backdrop == null || !GlassTokens.canBlur) {
        // No backdrop to sample (or no real-time blur): the same paint as the sampled path, just
        // opaque enough to hold labels without any artwork behind it. Clipped to the shape, since
        // a rectangular fill behind a 30dp corner is the one thing that gives a fallback away.
        val fill = surfaceTint.copy(alpha = (surfaceTint.alpha + 0.34f).coerceAtMost(0.72f))
        val fallback =
            remember(shape, elevation, fill, frost, scrim) {
                Modifier
                    .shadow(elevation = elevation, shape = shape, clip = false)
                    .clip(shape)
                    .drawWithContent {
                        drawGlassFill(fill, frost, scrim)
                        drawContent()
                    }
            }
        return then(fallback)
    }

    // The draw node records its own layer with the optical chain, and callers recompose often
    // (focus, luminance, selection state). Rebuild the modifier only when an optical input
    // actually changes; fresh lambdas on every recomposition would re-record every pane.
    val sampled =
        remember(backdrop, shape, surfaceTint, frost, scrim, elevation, specular) {
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        // Order matters. Vibrancy before the blur: applied after it just
                        // over-saturates the smear instead of the colours it came from.
                        vibrancy()
                        // One small blur for the whole app, the same 2dp (panelBlur) the capsules
                        // use, so the artwork stays crisp enough for the lens to visibly bend it.
                        blur(GlassTokens.panelBlur.toPx())
                        // The same lens the bar and the selection pill use (clearLens): size-aware,
                        // with depth pull and chromatic dispersion.
                        clearLens(
                            GlassTokens.refractionHeight.toPx(),
                            GlassTokens.refractionAmount.toPx(),
                        )
                    },
                    highlight = { specular.copy(alpha = GlassTokens.SPECULAR_ALPHA) },
                    shadow = {
                        Shadow(
                            radius = elevation,
                            offset = DpOffset(0.dp, elevation / 5),
                            color = Color.Black.copy(alpha = 0.26f),
                        )
                    },
                    onDrawSurface = {},
                ).drawWithContent {
                    // This lives in drawWithContent rather than in `drawBackdrop`'s onDrawSurface
                    // because that callback is not composited above a layer backdrop in
                    // 0.0.1-alpha02: the surface kept its rim, its lens and its blur while every
                    // tint, frost and scrim it was given silently went missing, which is exactly
                    // why panes looked like clear windows over pale artwork.
                    drawGlassFill(surfaceTint, frost, scrim)
                    drawContent()
                }
        }
    return then(sampled)
}

/**
 * The pane's own paint: tint, then frost, then the copy scrim.
 *
 * Shared by the sampled path and the no-backdrop fallback, so both are the same substance rather
 * than two recipes that drift apart. The material supplies the edge, the lens and the light; this
 * supplies only what is laid on the face. It paints *under* the children — drawn after
 * `drawContent()` it would dim every label in the pane.
 */
private fun DrawScope.drawGlassFill(
    tint: Color,
    frost: Float,
    scrim: Float,
) {
    if (tint.alpha > 0f) drawRect(tint)
    if (frost > 0f) drawRect(color = Color.White.copy(alpha = frost))

    // No gloss ramp here: a painted diagonal white mask on the face is the artificial shine
    // the material's own rim is supposed to supply (and it washed out the top-left of every
    // pane and dialog). The face is only tint, frost and the copy scrim.
    //
    // Content scrim. Clear glass over a photograph is a beautiful surface and a terrible
    // background for type, so panels that carry copy darken their lower half and their left edge
    // very slightly. It is a gradient rather than a fill: the top of the pane stays perfectly
    // clear, which is what keeps the material reading as glass instead of smoked plastic.
    if (scrim > 0f) {
        drawRect(
            brush =
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.34f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.30f * scrim),
                ),
        )
        drawRect(
            brush =
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.20f * scrim),
                    0.34f to Color.Black.copy(alpha = 0.06f * scrim),
                    0.62f to Color.Transparent,
                ),
        )
    }
}

/**
 * A pane of glass to place behind a group of controls: the same material and lens as
 * [glassSurface], plus the spring entrance.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = GlassTokens.panelShape,
    tint: Color = Color.Transparent,
    frost: Float = GlassTokens.FROST,
    elevation: Dp = GlassTokens.panelElevation,
    scrim: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .glassEnter(fromScale = 0.975f)
                .glassSurface(
                    shape = shape,
                    tint = tint,
                    frost = frost,
                    elevation = elevation,
                    scrim = scrim,
                ),
        content = content,
    )
}

/**
 * The floating chrome: a capsule in the top bar, a sub-navigation strip, the search field, the
 * alphabet rail.
 *
 * ArchiveTune's Liquid Glass navigation-bar material, adapted from its
 * `FloatingNavigationToolbar` / `LiquidGlass.kt` (NatuneGroup/ArchiveTune, GPL-3.0): the same
 * clear 2dp blur, vibrancy, lens with depth pull and dispersion, static white specular rim and
 * 10dp lift as ArchiveTune's own bar. The default silhouette is the rounded square rather than
 * a full pill so the lens has flat faces to bend (see [GlassTokens.barCorner]).
 */
@Composable
fun Modifier.glassCapsule(
    shape: Shape = GlassTokens.barShape,
    enabled: Boolean = LocalLiquidGlass.current,
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
    highlight: (() -> Highlight?)? = null,
): Modifier {
    if (!enabled) return this
    return liquidGlassMaterial(
        backdrop = backdrop,
        shape = shape,
        role = LiquidGlassRole.NavigationBar,
        highlight = highlight,
    )
}

/**
 * ArchiveTune's selection lens (`LiquidGlass.kt`, role `SelectionLens`, NatuneGroup/ArchiveTune,
 * GPL-3.0) with Wholphin tuning: a clear lens with no blur, a base refraction at rest
 * (`selectionLensHeight` 14dp / `selectionLensAmount` 20dp) that deepens with [progress],
 * depthEffect and chromatic aberration, the shared specular rim, and a light dark/light surface
 * tint drawn over the sampled backdrop. Shared by the sub-tab sliding lens and the top bar's
 * selected destination.
 */
@Composable
fun Modifier.glassSelectionLens(
    shape: Shape = GlassTokens.barItemShape,
    progress: () -> Float = { 0f },
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
): Modifier {
    if (!LocalLiquidGlass.current) return this
    val reduced = LocalReduceMotion.current
    val p = { if (reduced) 0f else progress().coerceIn(0f, 1f) }
    val dark = M3MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return liquidGlassMaterial(
        backdrop = backdrop,
        shape = shape,
        role = LiquidGlassRole.SelectionLens,
        progress = p,
        onDrawSurface = {
            val value = p()
            drawRect(
                color = if (dark) Color.Black else Color.White,
                alpha = (if (dark) 0.18f else 0.08f) * (1f - value),
            )
            drawRect(Color.Black.copy(alpha = 0.03f * value))
        },
    )
}

/**
 * The deck behind the playback controls.
 *
 * A floating pane rather than a full-width bar, so the picture keeps its edges and the deck reads
 * as chrome laid over the film. It passes `backdrop = null` for the same reason dialogs do — but
 * here the cause is the video surface: it is composited by the platform, not by Compose, so the
 * sampled layer holds whatever artwork the page behind the player still has, not the film. The
 * tinted fallback is the honest material over video, and the rim and lift still place it.
 */
@Composable
fun Modifier.glassPlayerDeck(
    shape: Shape = GlassTokens.panelShape,
): Modifier =
    glassSurface(
        shape = shape,
        backdrop = null,
        tint = GlassTokens.playerTint,
        scrim = GlassTokens.PLAYER_SCRIM,
        elevation = GlassTokens.islandElevation,
    )

/**
 * The wash palette's crossfade, sampled from the shared clock instead of a per-frame
 * `animateColorAsState`.
 *
 * A focus change retargets three colours; each is interpolated over 1250ms with
 * [FastOutSlowInEasing]. Because the transition is evaluated inside the wash's draw lambda from
 * [BackdropFrameClock.elapsedNanos], palette changes advance at the same ~24fps tick as the drift
 * instead of re-recording the backdrop layer at display rate for 1.25s after every D-pad move.
 * Retargeting mid-flight starts from the colour that is currently displayed, so nothing snaps.
 */
private class GlassWashPalette {
    private var fromPrimary = Color.Transparent
    private var fromSecondary = Color.Transparent
    private var fromTertiary = Color.Transparent
    private var targetPrimary = Color.Transparent
    private var targetSecondary = Color.Transparent
    private var targetTertiary = Color.Transparent
    private var startedAtMs = 0.0
    private var hasPalette = false

    var currentPrimary = Color.Transparent
        private set
    var currentSecondary = Color.Transparent
        private set
    var currentTertiary = Color.Transparent
        private set

    fun update(
        elapsedMs: Double,
        reduced: Boolean,
        primary: Color,
        secondary: Color,
        tertiary: Color,
    ) {
        if (!hasPalette) {
            hasPalette = true
            fromPrimary = primary
            fromSecondary = secondary
            fromTertiary = tertiary
            targetPrimary = primary
            targetSecondary = secondary
            targetTertiary = tertiary
            currentPrimary = primary
            currentSecondary = secondary
            currentTertiary = tertiary
            startedAtMs = elapsedMs
            return
        }
        if (targetPrimary != primary || targetSecondary != secondary || targetTertiary != tertiary) {
            fromPrimary = currentPrimary
            fromSecondary = currentSecondary
            fromTertiary = currentTertiary
            targetPrimary = primary
            targetSecondary = secondary
            targetTertiary = tertiary
            startedAtMs = elapsedMs
        }
        if (reduced) {
            currentPrimary = targetPrimary
            currentSecondary = targetSecondary
            currentTertiary = targetTertiary
            return
        }
        val progress = ((elapsedMs - startedAtMs) / 1250.0).coerceIn(0.0, 1.0).toFloat()
        val eased = FastOutSlowInEasing.transform(progress)
        currentPrimary = lerp(fromPrimary, targetPrimary, eased)
        currentSecondary = lerp(fromSecondary, targetSecondary, eased)
        currentTertiary = lerp(fromTertiary, targetTertiary, eased)
    }
}

/**
 * Paints the focused item's palette over the backdrop.
 *
 * Glass needs something to refract. Stock Wholphin keeps the artwork in the top-right corner and
 * fills the rest with an animated wash of the poster's colours; glass mode bleeds the artwork
 * across the whole frame instead, so this wash goes *on top* of it: the artwork keeps its detail,
 * and the frame still visibly shifts to match whatever is focused, which is the part of the stock
 * backdrop worth keeping.
 */
@Composable
fun GlassBackdropWash(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReduceMotion.current
    // The shell provides one paced clock that the ambient scene shares. Outside the shell (or in
    // a preview) the wash keeps its own clock; reduced motion holds the field at rest instead.
    val providedClock = LocalBackdropClock.current
    val fallbackClock = rememberBackdropFrameClock(active = providedClock == null && !reduced)
    val clock = if (reduced) null else providedClock ?: fallbackClock
    val drift = remember { GlassWanderDrift() }
    val palette = remember { GlassWashPalette() }
    Box(
        modifier =
            modifier.fillMaxSize().drawBehind {
                // Sampling inside the draw lambda keeps the wash off the composition and the
                // clock state read is what invalidates this draw, once per paced tick. Elapsed
                // time comes from the clock's accumulated nanoseconds (relative to when it became
                // active), not wall-clock uptime, so precision does not decay over long sessions.
                val elapsedMs = if (reduced) 0.0 else (clock?.elapsedNanos ?: 0L) / 1_000_000.0
                palette.update(elapsedMs, reduced, primary, secondary, tertiary)
                val primaryColor = palette.currentPrimary
                val secondaryColor = palette.currentSecondary
                val tertiaryColor = palette.currentTertiary
                val sample = if (reduced) GlassDriftSample.Zero else drift.sample(elapsedMs)
                val dx = sample.x
                val dy = sample.y
                val b = if (reduced) 0.5f else glassWashSweep(elapsedMs)
                // The colour pools wander the whole frame on ArchiveTune's BlurWanderDrift
                // pattern (random target, raised-cosine glide, random rotation), so the glass
                // always has fresh moving light to bend even when the focused artwork is still.
                val secondaryCenter =
                    Offset(
                        size.width * (0.30f + 0.34f * dx),
                        size.height * (0.26f + 0.32f * dy),
                    )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(secondaryColor.copy(alpha = 0.24f), Color.Transparent),
                        center = secondaryCenter,
                        radius = size.width * 0.82f,
                    ),
                )
                val primaryCenter =
                    Offset(
                        size.width * (0.70f - 0.32f * dx),
                        size.height * (0.76f - 0.30f * dy),
                    )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent),
                        center = primaryCenter,
                        radius = size.width * 0.84f,
                    ),
                )
                val tertiaryCenter =
                    Offset(
                        size.width * (0.70f + 0.28f * dy),
                        size.height * (0.18f - 0.26f * dx),
                    )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(tertiaryColor.copy(alpha = 0.17f), Color.Transparent),
                        center = tertiaryCenter,
                        radius = size.width * 0.64f,
                    ),
                )
                // Two soft specular bands cross the frame: one follows the slow sweep phase,
                // the other turns with the drift rotation so the highlight never repeats.
                rotate(degrees = -18f + 0.35f * sample.rotation) {
                    val bandWidth = size.width * 0.28f
                    val x = -size.width * 0.35f + b * size.width * 1.6f
                    drawRect(
                        brush =
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.06f),
                                1f to Color.Transparent,
                                startX = x,
                                endX = x + bandWidth,
                            ),
                        topLeft = Offset(x, -size.height * 0.5f),
                        size = Size(bandWidth, size.height * 2f),
                        blendMode = BlendMode.Plus,
                    )
                }
                rotate(degrees = 140f - 0.3f * sample.rotation) {
                    val bandWidth = size.width * 0.22f
                    val x = size.width * 0.2f + (0.5f - 0.5f * dy) * size.width * 1.2f
                    drawRect(
                        brush =
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.5f to Color.White.copy(alpha = 0.035f),
                                1f to Color.Transparent,
                                startX = x,
                                endX = x + bandWidth,
                            ),
                        topLeft = Offset(x, -size.height * 0.5f),
                        size = Size(bandWidth, size.height * 2f),
                        blendMode = BlendMode.Plus,
                    )
                }
                // Vignette: keeps the frame edges quiet so floating chrome reads as the top layer.
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.06f),
                        0.5f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.18f),
                    ),
                )
            },
    )
}
