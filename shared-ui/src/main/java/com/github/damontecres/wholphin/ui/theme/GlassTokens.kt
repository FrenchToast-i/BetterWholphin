package com.github.damontecres.wholphin.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kashif_e.backdrop.highlight.Highlight
import com.kashif_e.backdrop.highlight.HighlightStyle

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
    val dialogTint = Color.Black.copy(alpha = 0.40f)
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
