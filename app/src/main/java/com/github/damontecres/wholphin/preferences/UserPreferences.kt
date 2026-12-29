package com.github.damontecres.wholphin.preferences

import com.github.damontecres.wholphin.data.model.JellyfinUserPreferences
import com.github.damontecres.wholphin.services.AccountPreferences
import com.github.damontecres.wholphin.ui.theme.ExpressiveContrast
import com.github.damontecres.wholphin.ui.theme.UiLook
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode
import org.jellyfin.sdk.model.api.UserConfiguration

/**
 * A combination of the app-specific preferences and server-side user configuration
 */
data class UserPreferences(
    val appPreferences: AppPreferences,
    val userPreferences: JellyfinUserPreferences?,
    /** Settings that belong to the signed-in account rather than to the device. */
    val account: AccountPreferences = AccountPreferences.Default,
) {
    /**
     * Whether the Liquid Glass material is on, resolved for this account.
     *
     * An account may override the device switch; with no override the device value is the
     * answer. Every surface reads this rather than the raw preference so the two profiles on a
     * television can disagree about the look.
     */
    val liquidGlass: Boolean
        get() = resolveLiquidGlass(account, appPreferences.interfacePreferences)

    /**
     * Whether Material 3 Expressive is on for this account, as stored.
     *
     * Glass is its own design system, so [expressiveUi] is the flag the UI actually reads:
     * Liquid Glass wins if old preferences ever carry both. The settings switches keep the two
     * exclusive.
     */
    val materialExpressive: Boolean
        get() = resolveMaterialExpressive(account, appPreferences.interfacePreferences)

    /** Material 3 Expressive is active: the toggle is on and Liquid Glass is off. */
    val expressiveUi: Boolean
        get() = resolveExpressiveUi(liquidGlass, materialExpressive)

    /** The single three-way look resolved for this account. */
    val look: UiLook
        get() =
            when {
                liquidGlass -> UiLook.Glass
                expressiveUi -> UiLook.Expressive
                else -> UiLook.Classic
            }

    /** Contrast level for the Expressive look, stored on the device. */
    val expressiveContrast: ExpressiveContrast
        get() = appPreferences.interfacePreferences.contrast.toExpressiveContrast()

    /**
     * The TMDB key in force for this account.
     *
     * `null` on the account means "use the device key"; an empty string is an explicit choice
     * not to discover, so it must not fall through to the device key.
     */
    val tmdbApiKey: String
        get() =
            (account.tmdbApiKey ?: appPreferences.interfacePreferences.tmdbApiKey).trim()

    /** Whether this profile takes part in the household's Seerr connection. */
    val seerrEnabled: Boolean
        get() = account.seerrEnabled

    /**
     * Whether the interface is stripped to watching only.
     *
     * A television is shared, so the switch lives on the device rather than in a profile. When it
     * is on, discovery, requests, My List and For You are gone from every surface that reads this
     * value, and the nav drawer drops its Discover door regardless of the Seerr flag.
     */
    val livingRoom: Boolean
        get() = appPreferences.interfacePreferences.livingRoom
}

/**
 * Resolve Liquid Glass for an account and the device preference file.
 *
 * An account override always wins. Otherwise an old device file that never saved a look choice
 * (the proto field is absent/false and [InterfacePreferences.lookChosen] is not set) defaults
 * to glass, while a device that explicitly chose Classic or Expressive keeps that choice.
 */
internal fun resolveLiquidGlass(
    account: AccountPreferences,
    interfacePreferences: InterfacePreferences,
): Boolean =
    account.liquidGlass ?: when {
        account.materialExpressive == true -> false
        interfacePreferences.lookChosen || interfacePreferences.materialExpressive ->
            interfacePreferences.liquidGlass
        else -> true
    }

/** Resolve Material 3 Expressive with the same rules as [resolveLiquidGlass]. */
internal fun resolveMaterialExpressive(
    account: AccountPreferences,
    interfacePreferences: InterfacePreferences,
): Boolean =
    account.materialExpressive ?: when {
        account.liquidGlass == true -> false
        interfacePreferences.lookChosen || interfacePreferences.materialExpressive ->
            interfacePreferences.materialExpressive
        else -> false
    }

/** The one rule for the active look: Material 3 Expressive needs its toggle on and glass off. */
internal fun resolveExpressiveUi(
    liquidGlass: Boolean,
    materialExpressive: Boolean,
): Boolean = !liquidGlass && materialExpressive

val DefaultUserConfiguration =
    UserConfiguration(
        playDefaultAudioTrack = true,
        displayMissingEpisodes = false,
        groupedFolders = listOf(),
        subtitleMode = SubtitlePlaybackMode.DEFAULT,
        displayCollectionsView = false,
        enableLocalPassword = false,
        orderedViews = listOf(),
        latestItemsExcludes = listOf(),
        myMediaExcludes = listOf(),
        hidePlayedInLatest = true,
        rememberAudioSelections = true,
        rememberSubtitleSelections = true,
        enableNextEpisodeAutoPlay = true,
    )

/** Maps the stored contrast setting to the theme's contrast level. */
internal fun ContrastLevel.toExpressiveContrast(): ExpressiveContrast =
    when (this) {
        ContrastLevel.CONTRAST_MEDIUM -> ExpressiveContrast.Medium
        ContrastLevel.CONTRAST_HIGH -> ExpressiveContrast.High
        else -> ExpressiveContrast.Standard
    }
