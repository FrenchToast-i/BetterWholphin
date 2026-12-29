package com.github.damontecres.wholphin.preferences

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.preferences.ConditionalPreferences
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.preferences.PreferenceValidation
import com.github.damontecres.wholphin.util.DebugLogTree
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A preference that can be stored in [AppPreferences].
 *
 * @param T The type of the preference value.
 */
sealed interface AppPreference<Pref, T> {
    /**
     * String resource ID for the title of the preference
     */
    @get:StringRes
    val title: Int

    /**
     * Default value for the preference for UI purposes
     */
    val defaultValue: T

    /**
     * A function that gets the value from the [AppPreferences] object for UI purposes. This means
     * that it should return the value that is displayed in the UI, which isn't necessarily the raw value
     */
    val getter: (prefs: Pref) -> T

    /**
     * A function that sets the value in the [AppPreferences] object from the UI. It should convert the value if needed
     */
    val setter: (prefs: Pref, value: T) -> Pref

    fun summary(
        context: Context,
        value: T?,
    ): String? = null

    fun validate(
        prefs: Pref,
        value: T,
    ): PreferenceValidation = PreferenceValidation.Valid

    companion object {
        val SkipForward =
            AppSliderPreference<AppPreferences>(
                title = R.string.skip_forward_preference,
                defaultValue = 30,
                min = 5,
                max = 5.minutes.inWholeSeconds,
                interval = 5,
                getter = {
                    it.playbackPreferences.skipForwardMs
                        .milliseconds.inWholeSeconds
                },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        skipForwardMs = value.seconds.inWholeMilliseconds
                    }
                },
                summarizer = { value ->
                    if (value != null) {
                        WholphinApplication.instance.resources.getQuantityString(
                            R.plurals.seconds,
                            value.toInt(),
                            value.toInt(),
                        )
                    } else {
                        null
                    }
                },
            )

        val SkipBack =
            AppSliderPreference<AppPreferences>(
                title = R.string.skip_back_preference,
                defaultValue = 10,
                min = 5,
                max = 5.minutes.inWholeSeconds,
                interval = 5,
                getter = {
                    it.playbackPreferences.skipBackMs
                        .milliseconds.inWholeSeconds
                },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        skipBackMs = value.seconds.inWholeMilliseconds
                    }
                },
                summarizer = { value ->
                    if (value != null) {
                        WholphinApplication.instance.resources.getQuantityString(
                            R.plurals.seconds,
                            value.toInt(),
                            value.toInt(),
                        )
                    } else {
                        null
                    }
                },
            )

        val ControllerTimeout =
            AppSliderPreference<AppPreferences>(
                title = R.string.hide_controller_timeout,
                defaultValue = 5000,
                min = 500,
                max = 15.seconds.inWholeMilliseconds,
                interval = 100,
                getter = { it.playbackPreferences.controllerTimeoutMs },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { controllerTimeoutMs = value }
                },
                summarizer = { value ->
                    value?.let {
                        WholphinApplication.instance.getString(
                            R.string.decimal_seconds,
                            value / 1000.0,
                        )
                    }
                },
            )

        val SeekBarSteps =
            AppSliderPreference<AppPreferences>(
                title = R.string.seek_bar_steps,
                defaultValue = 16,
                min = 4,
                max = 64,
                interval = 1,
                getter = { it.playbackPreferences.seekBarSteps.toLong() },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { seekBarSteps = value.toInt() }
                },
                summarizer = { value -> value?.toString() },
            )

        val HomePageItems =
            AppSliderPreference<AppPreferences>(
                title = R.string.max_homepage_items,
                defaultValue = 25,
                min = 5,
                max = 50,
                interval = 1,
                getter = { it.homePagePreferences.maxItemsPerRow.toLong() },
                setter = { prefs, value ->
                    prefs.updateHomePagePreferences { maxItemsPerRow = value.toInt() }
                },
                summarizer = { value -> value?.toString() },
            )

        val MaxDaysNextUpOptions = listOf(7, 14, 30, 60, 90, 180, 365)
        val MaxDaysNextUp =
            AppSliderPreference<AppPreferences>(
                title = R.string.max_days_next_up,
                defaultValue = -1,
                min = 0,
                // Max is "no limit" stored as -1
                max = MaxDaysNextUpOptions.lastIndex + 1L,
                interval = 1,
                getter = {
                    MaxDaysNextUpOptions
                        .indexOf(it.homePagePreferences.maxDaysNextUp)
                        .takeIf { it in MaxDaysNextUpOptions.indices }
                        ?.toLong()
                        ?: MaxDaysNextUpOptions.size.toLong()
                },
                setter = { prefs, index ->
                    prefs.updateHomePagePreferences {
                        maxDaysNextUp = MaxDaysNextUpOptions.getOrNull(index.toInt()) ?: -1
                    }
                },
                summarizer = { value ->
                    if (value != null) {
                        val v = MaxDaysNextUpOptions.getOrNull(value.toInt()) ?: -1
                        if (v == -1) {
                            WholphinApplication.instance.getString(R.string.no_limit)
                        } else {
                            WholphinApplication.instance.resources.getQuantityString(
                                R.plurals.days,
                                v,
                                v.toString(),
                            )
                        }
                    } else {
                        null
                    }
                },
            )

        val RewatchNextUp =
            AppSwitchPreference<AppPreferences>(
                title = R.string.rewatch_next_up,
                defaultValue = false,
                getter = { it.homePagePreferences.enableRewatchingNextUp },
                setter = { prefs, value ->
                    prefs.updateHomePagePreferences { enableRewatchingNextUp = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val HomeClickToPlay =
            AppChoicePreference<AppPreferences, Boolean>(
                title = R.string.continue_watching_click_behavior,
                defaultValue = false,
                getter = { it.homePagePreferences.clickToPlay },
                setter = { prefs, value ->
                    prefs.updateHomePagePreferences { clickToPlay = value }
                },
                displayValues = R.array.home_click_to_play_options,
                indexToValue = { it != 0 },
                valueToIndex = { if (it) 1 else 0 },
            )

        val PlayThemeMusic =
            AppChoicePreference<AppPreferences, ThemeSongVolume>(
                title = R.string.play_theme_music,
                defaultValue = ThemeSongVolume.MEDIUM,
                getter = { it.interfacePreferences.playThemeSongs },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { playThemeSongs = value }
                },
                displayValues = R.array.theme_song_volume,
                indexToValue = { ThemeSongVolume.forNumber(it) },
                valueToIndex = { if (it != ThemeSongVolume.UNRECOGNIZED) it.number else 0 },
            )

        val PlaybackDebugInfo =
            AppSwitchPreference<AppPreferences>(
                title = R.string.playback_debug_info,
                defaultValue = false,
                getter = { it.playbackPreferences.showDebugInfo },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { showDebugInfo = value }
                },
                summaryOn = R.string.show,
                summaryOff = R.string.hide,
            )

        val AutoPlayNextUp =
            AppSwitchPreference<AppPreferences>(
                title = R.string.auto_play_next,
                defaultValue = true,
                getter = { it.playbackPreferences.autoPlayNext },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { autoPlayNext = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val SkipBackOnResume =
            AppSliderPreference<AppPreferences>(
                title = R.string.skip_back_on_resume_preference,
                defaultValue = 0,
                min = 0,
                max = 10,
                interval = 1,
                getter = { it.playbackPreferences.skipBackOnResumeSeconds.milliseconds.inWholeSeconds },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        skipBackOnResumeSeconds = value.seconds.inWholeMilliseconds
                    }
                },
                summarizer = { value ->
                    if (value == 0L) {
                        WholphinApplication.instance.getString(R.string.disabled)
                    } else {
                        "${value}s"
                    }
                },
            )

        val AutoPlayNextDelay =
            AppSliderPreference<AppPreferences>(
                title = R.string.auto_play_next_delay,
                defaultValue = 15,
                min = 0,
                max = 60,
                interval = 5,
                getter = { it.playbackPreferences.autoPlayNextDelaySeconds },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { autoPlayNextDelaySeconds = value }
                },
                summarizer = { value ->
                    if (value == null) {
                        ""
                    } else if (value == 0L) {
                        WholphinApplication.instance.getString(R.string.immediate)
                    } else {
                        WholphinApplication.instance.resources.getQuantityString(
                            R.plurals.seconds,
                            value.toInt(),
                            value.toInt(),
                        )
                    }
                },
            )

        val PassOutProtection =
            AppSliderPreference<AppPreferences>(
                title = R.string.pass_out_protection,
                defaultValue = 2,
                min = 0,
                max = 3,
                interval = 1,
                getter = { it.playbackPreferences.passOutProtectionMs.milliseconds.inWholeHours },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        passOutProtectionMs = value.hours.inWholeMilliseconds
                    }
                },
                summarizer = { value ->
                    if (value == null) {
                        ""
                    } else if (value == 0L) {
                        WholphinApplication.instance.getString(R.string.disabled)
                    } else {
                        WholphinApplication.instance.resources.getQuantityString(
                            R.plurals.hours,
                            value.toInt(),
                            value.toInt(),
                        )
                    }
                },
            )

        const val MEGA_BIT = 1024 * 1024L
        const val DEFAULT_BITRATE = 100 * MEGA_BIT
        val bitrateValues =
            listOf(
                500 * 1024L,
                750 * 1024L,
                1 * MEGA_BIT,
                2 * MEGA_BIT,
                3 * MEGA_BIT,
                5 * MEGA_BIT,
                8 * MEGA_BIT,
                10 * MEGA_BIT,
                15 * MEGA_BIT,
                20 * MEGA_BIT,
                *(30..100 step 10).map { it * MEGA_BIT }.toTypedArray(),
                *(120..200 step 20).map { it * MEGA_BIT }.toTypedArray(),
            )
        val MaxBitrate =
            AppSliderPreference<AppPreferences>(
                title = R.string.max_bitrate,
                defaultValue = bitrateValues.indexOf(DEFAULT_BITRATE).toLong(),
                min = 0,
                max = bitrateValues.size - 1L,
                interval = 1,
                getter = {
                    // A stored value that is not in the list (older build or edited store) must
                    // not put the slider at -1.
                    bitrateValues.indexOf(it.playbackPreferences.maxBitrate).coerceAtLeast(0).toLong()
                },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        maxBitrate = bitrateValues.getOrNull(value.toInt()) ?: DEFAULT_BITRATE
                    }
                },
                summarizer = { value ->
                    if (value != null) {
                        val v = bitrateValues.getOrNull(value.toInt()) ?: DEFAULT_BITRATE
                        formatMaxBitrate(v)
                    } else {
                        null
                    }
                },
            )

        val MaxResolutionPref =
            AppChoicePreference<AppPreferences, MaxResolution>(
                title = R.string.max_resolution,
                defaultValue = MaxResolution.NO_LIMIT,
                getter = { MaxResolution.fromValue(it.playbackPreferences.overrides.maxResolution) },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { maxResolution = value.value }
                },
                displayValues = R.array.max_resolution_options,
                indexToValue = { MaxResolution.entries.getOrNull(it) ?: MaxResolution.NO_LIMIT },
                valueToIndex = { it.ordinal },
            )

        /**
         * The one switch that decides whether the server may re-encode anything.
         *
         * The household opted in: the server may re-encode a title this device cannot play.
         * Direct play is still preferred; "Play with transcoding" on the item remains the
         * deliberate, per-title escape hatch.
         */
        val AllowTranscoding =
            AppSwitchPreference<AppPreferences>(
                title = R.string.allow_transcoding,
                defaultValue = true,
                getter = { it.playbackPreferences.allowTranscoding },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { allowTranscoding = value }
                },
                summaryOn = R.string.allow_transcoding_on,
                summaryOff = R.string.allow_transcoding_off,
            )

        val Ac3Supported =
            AppSwitchPreference<AppPreferences>(
                title = R.string.ac3_supported,
                defaultValue = true,
                getter = { it.playbackPreferences.overrides.ac3Supported },
                setter = { prefs, value ->
                    if (!value) prefs.updateExperimentalPreferences { preferAc3Surround = false }
                    prefs.updatePlaybackOverrides {
                        ac3Supported = value
                    }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val DownMixStereo =
            AppSwitchPreference<AppPreferences>(
                title = R.string.downmix_stereo,
                defaultValue = false,
                getter = { it.playbackPreferences.overrides.downmixStereo },
                setter = { prefs, value ->
                    if (value) prefs.updateExperimentalPreferences { preferAc3Surround = false }
                    prefs.updatePlaybackOverrides {
                        downmixStereo = value
                    }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )
        val AssSubtitleMode =
            AppChoicePreference<AppPreferences, AssPlaybackMode>(
                title = R.string.ass_subtitle_playback,
                defaultValue = AssPlaybackMode.ASS_LIBASS,
                getter = { it.playbackPreferences.overrides.assPlaybackMode },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { assPlaybackMode = value }
                },
                displayValues = R.array.ass_subtitle_modes,
                subtitles = R.array.ass_subtitle_modes_summary,
                indexToValue = { AssPlaybackMode.forNumber(it) },
                valueToIndex = { if (it != AssPlaybackMode.UNRECOGNIZED) it.number else AssPlaybackMode.ASS_LIBASS.number },
            )
        val DirectPlayPgs =
            AppSwitchPreference<AppPreferences>(
                title = R.string.direct_play_pgs,
                defaultValue = true,
                getter = { it.playbackPreferences.overrides.directPlayPgs },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { directPlayPgs = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val Hdr10Override =
            AppChoicePreference<AppPreferences, HdrOverrideMode>(
                title = R.string.hdr10_override,
                defaultValue = HdrOverrideMode.HDR_OVERRIDE_AUTO,
                getter = { it.playbackPreferences.overrides.hdr10Override },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { hdr10Override = value }
                },
                displayValues = R.array.hdr_override_modes,
                indexToValue = { HdrOverrideMode.forNumber(it) ?: HdrOverrideMode.HDR_OVERRIDE_AUTO },
                valueToIndex = { if (it != HdrOverrideMode.UNRECOGNIZED) it.number else 0 },
            )

        val Hdr10PlusOverride =
            AppChoicePreference<AppPreferences, HdrOverrideMode>(
                title = R.string.hdr10_plus_override,
                defaultValue = HdrOverrideMode.HDR_OVERRIDE_AUTO,
                getter = { it.playbackPreferences.overrides.hdr10PlusOverride },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { hdr10PlusOverride = value }
                },
                displayValues = R.array.hdr_override_modes,
                indexToValue = { HdrOverrideMode.forNumber(it) ?: HdrOverrideMode.HDR_OVERRIDE_AUTO },
                valueToIndex = { if (it != HdrOverrideMode.UNRECOGNIZED) it.number else 0 },
            )

        val DoviProfile5Override =
            AppChoicePreference<AppPreferences, HdrOverrideMode>(
                title = R.string.dovi_profile_5,
                defaultValue = HdrOverrideMode.HDR_OVERRIDE_AUTO,
                getter = { it.playbackPreferences.overrides.doviProfile5Override },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { doviProfile5Override = value }
                },
                displayValues = R.array.hdr_override_modes,
                indexToValue = { HdrOverrideMode.forNumber(it) ?: HdrOverrideMode.HDR_OVERRIDE_AUTO },
                valueToIndex = { if (it != HdrOverrideMode.UNRECOGNIZED) it.number else 0 },
            )

        val DoviProfile7Override =
            AppChoicePreference<AppPreferences, HdrOverrideMode>(
                title = R.string.dovi_profile_7,
                defaultValue = HdrOverrideMode.HDR_OVERRIDE_AUTO,
                getter = { it.playbackPreferences.overrides.doviProfile7Override },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { doviProfile7Override = value }
                },
                displayValues = R.array.hdr_override_modes,
                indexToValue = { HdrOverrideMode.forNumber(it) ?: HdrOverrideMode.HDR_OVERRIDE_AUTO },
                valueToIndex = { if (it != HdrOverrideMode.UNRECOGNIZED) it.number else 0 },
            )

        val DoviProfile8Override =
            AppChoicePreference<AppPreferences, HdrOverrideMode>(
                title = R.string.dovi_profile_8,
                defaultValue = HdrOverrideMode.HDR_OVERRIDE_AUTO,
                getter = { it.playbackPreferences.overrides.doviProfile8Override },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { doviProfile8Override = value }
                },
                displayValues = R.array.hdr_override_modes,
                indexToValue = { HdrOverrideMode.forNumber(it) ?: HdrOverrideMode.HDR_OVERRIDE_AUTO },
                valueToIndex = { if (it != HdrOverrideMode.UNRECOGNIZED) it.number else 0 },
            )

        val DecodeAv1 =
            AppSwitchPreference<AppPreferences>(
                title = R.string.software_decoding_av1,
                defaultValue = true,
                getter = { it.playbackPreferences.overrides.decodeAv1 },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { decodeAv1 = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val CinemaMode =
            AppSwitchPreference<AppPreferences>(
                title = R.string.cinema_mode,
                defaultValue = true,
                getter = { it.playbackPreferences.cinemaMode },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { cinemaMode = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val RememberSelectedTab =
            AppSwitchPreference<AppPreferences>(
                title = R.string.remember_selected_tab,
                defaultValue = false,
                getter = { it.interfacePreferences.rememberSelectedTab },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { rememberSelectedTab = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val ThemeColors =
            AppChoicePreference<AppPreferences, AppThemeColors>(
                title = R.string.app_theme,
                defaultValue = AppThemeColors.PURPLE,
                getter = { it.interfacePreferences.appThemeColors },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { appThemeColors = value }
                },
                displayValues = R.array.app_theme_colors,
                indexToValue = { AppThemeColors.forNumber(it) },
                valueToIndex = { if (it != AppThemeColors.UNRECOGNIZED) it.number else 0 },
            )

        /** Snowfall strength across the app while the Christmas theme is active. */
        val ChristmasSnow =
            AppChoicePreference<AppPreferences, ChristmasSnowLevel>(
                title = R.string.christmas_snow,
                defaultValue = ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM,
                getter = { it.interfacePreferences.christmasSnow },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { christmasSnow = value }
                },
                displayValues = R.array.christmas_snow_levels,
                indexToValue = { ChristmasSnowLevel.forNumber(it) ?: ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM },
                valueToIndex = {
                    if (it != ChristmasSnowLevel.UNRECOGNIZED) {
                        it.number
                    } else {
                        ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM.number
                    }
                },
            )

        /** The string of bulbs along the top of the app while the Christmas theme is active. */
        val ChristmasLights =
            AppSwitchPreference<AppPreferences>(
                title = R.string.christmas_lights,
                defaultValue = true,
                getter = { it.interfacePreferences.christmasLights },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { christmasLights = value }
                },
                summary = R.string.christmas_lights_summary,
            )

        val MaterialExpressive =
            AppSwitchPreference<AppPreferences>(
                title = R.string.material_expressive_mode,
                defaultValue = false,
                getter = { it.interfacePreferences.materialExpressive },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences {
                        materialExpressive = value
                        lookChosen = true
                        if (value) liquidGlass = false
                    }
                },
                summary = R.string.material_expressive_mode_summary,
            )

        val LiquidGlass =
            AppSwitchPreference<AppPreferences>(
                title = R.string.liquid_glass_mode,
                defaultValue = true,
                getter = { it.interfacePreferences.liquidGlass },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences {
                        liquidGlass = value
                        lookChosen = true
                        if (value) materialExpressive = false
                    }
                },
                summary = R.string.liquid_glass_mode_summary,
            )

        /**
         * The single three-way Look selector. Handled specially on the settings page because
         * it is a pill selector with a live preview, not a switch; this entry supplies its
         * title, summary and group position.
         */
        val Look =
            AppClickablePreference<AppPreferences>(
                title = R.string.look,
                summary = R.string.look_summary,
            )

        /** Contrast level for the Expressive look, handled specially as inline pills. */
        val Contrast =
            AppClickablePreference<AppPreferences>(
                title = R.string.contrast_level,
                summary = R.string.contrast_summary,
            )

        /**
         * Strip the app to the things the household actually watches.
         *
         * A device switch rather than a profile one: it says what the television is for, not
         * what one person prefers. On, the Discover door, the requests rail, My List and For You
         * are gone, and Home keeps the watch rows, the season and the library.
         */
        val LivingRoom =
            AppSwitchPreference<AppPreferences>(
                title = R.string.living_room_mode,
                defaultValue = false,
                getter = { it.interfacePreferences.livingRoom },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { livingRoom = value }
                },
                summary = R.string.living_room_mode_summary,
            )

        /**
         * Whether this profile takes part in Seerr discovery and requests.
         *
         * The stored value lives in [com.github.damontecres.wholphin.services.AccountPreferences]
         * because a request identity belongs to a person, not to the television: one profile may
         * keep its Discover door while another has it switched off. The switch is handled
         * specially on the settings page; this entry exists so the row has a title, a summary and
         * a place in the group.
         */
        val SeerrEnabled =
            AppSwitchPreference<AppPreferences>(
                title = R.string.seerr_enabled,
                defaultValue = true,
                getter = { true },
                setter = { prefs, _ -> prefs },
                summary = R.string.seerr_enabled_summary,
            )

        /**
         * A control on the glass top bar, expressed as "visible" in the UI while stored as the
         * matching `hide_*` flag so that an unstored preference still shows the control.
         */
        private fun topBarToggle(
            title: Int,
            hidden: (TopBarPreferences) -> Boolean,
            setHidden: TopBarPreferences.Builder.(Boolean) -> Unit,
        ) = AppSwitchPreference<AppPreferences>(
            title = title,
            defaultValue = true,
            getter = { !hidden(it.interfacePreferences.topBarPreferences) },
            setter = { prefs, value ->
                prefs.updateInterfacePreferences {
                    topBarPreferences =
                        topBarPreferences
                            .toBuilder()
                            .apply { setHidden(!value) }
                            .build()
                }
            },
            summaryOn = R.string.enabled,
            summaryOff = R.string.disabled,
        )

        val TopBarHome =
            topBarToggle(
                R.string.top_bar_home,
                { it.hideHome },
                { hideHome = it },
            )

        val TopBarNowPlaying =
            topBarToggle(
                R.string.top_bar_now_playing,
                { it.hideNowPlaying },
                { hideNowPlaying = it },
            )

        val TopBarSearch =
            topBarToggle(
                R.string.top_bar_search,
                { it.hideSearch },
                { hideSearch = it },
            )

        val TopBarSettings =
            topBarToggle(
                R.string.top_bar_settings,
                { it.hideSettings },
                { hideSettings = it },
            )

        val TopBarProfile =
            topBarToggle(
                R.string.top_bar_profile,
                { it.hideProfile },
                { hideProfile = it },
            )

        val ShowLogos =
            AppSwitchPreference<AppPreferences>(
                title = R.string.prefer_logos,
                defaultValue = true,
                getter = { it.interfacePreferences.showLogos },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { showLogos = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val DisplayTogglesPref =
            AppMultiChoicePreference<AppPreferences, DisplayToggle>(
                title = R.string.display_toggles_title,
                summary = R.string.display_toggles_summary,
                defaultValue = DisplayToggle.entries.filterNot { it == DisplayToggle.UNRECOGNIZED },
                allValues = DisplayToggle.entries.filterNot { it == DisplayToggle.UNRECOGNIZED },
                displayValues = R.array.display_toggle_types,
                displayValuesSubtitles = R.array.display_toggle_types_subtitles,
                getter = {
                    it.interfacePreferences.displayTogglesList
                },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences {
                        clearDisplayToggles()
                        addAllDisplayToggles(value)
                    }
                },
            )

        val InstalledVersion =
            AppClickablePreference<AppPreferences>(
                title = R.string.installed_version,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        /** Save servers, profiles, logins and settings to one file in Downloads. */
        val ExportSettings =
            AppClickablePreference<AppPreferences>(
                title = R.string.export_settings,
                summary = R.string.export_settings_summary,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        /** Restore servers, profiles, logins and settings from an exported file. */
        val ImportSettings =
            AppClickablePreference<AppPreferences>(
                title = R.string.import_settings,
                summary = R.string.import_settings_summary,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val Update =
            AppClickablePreference<AppPreferences>(
                title = R.string.check_for_updates,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val AutoCheckForUpdates =
            AppSwitchPreference<AppPreferences>(
                title = R.string.auto_check_for_updates,
                defaultValue = true,
                getter = { it.autoCheckForUpdates },
                setter = { prefs, value ->
                    prefs.update { autoCheckForUpdates = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val UpdateUrl =
            AppStringPreference<AppPreferences>(
                title = R.string.update_url,
                // This build is published from the fork, not from upstream: pointing the default
                // at damontecres/Wholphin would offer every viewer an "update" that replaces
                // their install with somebody else's build. The key is editable, so a viewer who
                // wants upstream releases can still paste that URL in.
                defaultValue = "https://api.github.com/repos/FrenchToast-i/BetterWholphin/releases/latest",
                getter = { it.updateUrl },
                setter = { prefs, value ->
                    prefs.update { updateUrl = value }
                },
                summary = R.string.update_url_summary,
            )

        val OssLicenseInfo =
            AppDestinationPreference<AppPreferences>(
                title = R.string.license_info,
                destination = Destination.License,
            )

        val AdvancedSettings =
            AppDestinationPreference<AppPreferences>(
                title = R.string.advanced_settings,
                destination = Destination.Settings(PreferenceScreenOption.ADVANCED),
            )

        val BugReports =
            AppDestinationPreference<AppPreferences>(
                title = R.string.bug_reports,
                summary = R.string.bug_reports_summary,
                destination = Destination.BugReports,
            )

        val UserProfileSettings =
            AppDestinationPreference<AppPreferences>(
                title = R.string.override_user_profile_settings,
                destination = Destination.UserAppPreferences,
                summary = R.string.override_user_profile_settings_summary,
            )

        val SkipIntros =
            AppChoicePreference<AppPreferences, SkipSegmentBehavior>(
                title = R.string.skip_intro_behavior,
                defaultValue = SkipSegmentBehavior.ASK_TO_SKIP,
                getter = { it.playbackPreferences.skipIntros },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { skipIntros = value }
                },
                displayValues = R.array.skip_behaviors,
                indexToValue = { SkipSegmentBehavior.forNumber(it) },
                valueToIndex = { if (it != SkipSegmentBehavior.UNRECOGNIZED) it.number else 0 },
            )

        val SkipOutros =
            AppChoicePreference<AppPreferences, SkipSegmentBehavior>(
                title = R.string.skip_outro_behavior,
                defaultValue = SkipSegmentBehavior.ASK_TO_SKIP,
                getter = { it.playbackPreferences.skipOutros },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { skipOutros = value }
                },
                displayValues = R.array.skip_behaviors,
                indexToValue = { SkipSegmentBehavior.forNumber(it) },
                valueToIndex = { if (it != SkipSegmentBehavior.UNRECOGNIZED) it.number else 0 },
            )

        val SkipCommercials =
            AppChoicePreference<AppPreferences, SkipSegmentBehavior>(
                title = R.string.skip_commercials_behavior,
                defaultValue = SkipSegmentBehavior.ASK_TO_SKIP,
                getter = { it.playbackPreferences.skipCommercials },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { skipCommercials = value }
                },
                displayValues = R.array.skip_behaviors,
                indexToValue = { SkipSegmentBehavior.forNumber(it) },
                valueToIndex = { if (it != SkipSegmentBehavior.UNRECOGNIZED) it.number else 0 },
            )

        val SkipPreviews =
            AppChoicePreference<AppPreferences, SkipSegmentBehavior>(
                title = R.string.skip_previews_behavior,
                defaultValue = SkipSegmentBehavior.IGNORE,
                getter = { it.playbackPreferences.skipPreviews },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { skipPreviews = value }
                },
                displayValues = R.array.skip_behaviors,
                indexToValue = { SkipSegmentBehavior.forNumber(it) },
                valueToIndex = { if (it != SkipSegmentBehavior.UNRECOGNIZED) it.number else 0 },
            )

        val SkipRecaps =
            AppChoicePreference<AppPreferences, SkipSegmentBehavior>(
                title = R.string.skip_recap_behavior,
                defaultValue = SkipSegmentBehavior.IGNORE,
                getter = { it.playbackPreferences.skipRecaps },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { skipRecaps = value }
                },
                displayValues = R.array.skip_behaviors,
                indexToValue = { SkipSegmentBehavior.forNumber(it) },
                valueToIndex = { if (it != SkipSegmentBehavior.UNRECOGNIZED) it.number else 0 },
            )

        val SkipSegments =
            AppDestinationPreference<AppPreferences>(
                title = R.string.skip_behavior,
                summary = R.string.skip_behavior_summary,
                destination = Destination.Settings(PreferenceScreenOption.SKIP_SEGMENTS),
            )

        val DpadSeekModePref =
            AppChoicePreference<AppPreferences, DpadSeekMode>(
                title = R.string.d_pad_seek_mode_title,
                defaultValue = DpadSeekMode.SEEKBAR_MINIMAL,
                getter = { it.playbackPreferences.dpadSeekMode },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { dpadSeekMode = value }
                },
                displayValues = R.array.dpad_seek_mode_options,
                indexToValue = { DpadSeekMode.forNumber(it) },
                valueToIndex = { if (it != DpadSeekMode.UNRECOGNIZED) it.number else 0 },
                subtitles = R.array.dpad_seek_mode_summaries,
            )

        val GlobalContentScale =
            AppChoicePreference<AppPreferences, PrefContentScale>(
                title = R.string.global_content_scale,
                defaultValue = PrefContentScale.FIT,
                getter = { it.playbackPreferences.globalContentScale },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { globalContentScale = value }
                },
                displayValues = R.array.content_scale,
                indexToValue = { PrefContentScale.forNumber(it) },
                valueToIndex = { if (it != PrefContentScale.UNRECOGNIZED) it.number else 0 },
            )

        val FfmpegPreference =
            AppChoicePreference<AppPreferences, MediaExtensionStatus>(
                title = R.string.ffmpeg_extension_pref,
                defaultValue = MediaExtensionStatus.MES_FALLBACK,
                getter = { it.playbackPreferences.overrides.mediaExtensionsEnabled },
                setter = { prefs, value ->
                    prefs.updatePlaybackOverrides { mediaExtensionsEnabled = value }
                },
                displayValues = R.array.ffmpeg_extension_options,
                indexToValue = { MediaExtensionStatus.forNumber(it) },
                valueToIndex = { if (it != MediaExtensionStatus.UNRECOGNIZED) it.number else 0 },
            )

        val ClearImageCache =
            AppClickablePreference<AppPreferences>(
                title = R.string.clear_image_cache,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val UserPinnedNavDrawerItems =
            AppClickablePreference<AppPreferences>(
                title = R.string.nav_drawer_pins,
                summary = R.string.nav_drawer_pins_summary,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val CustomizeHome =
            AppDestinationPreference<AppPreferences>(
                title = R.string.customize_home,
                destination = Destination.HomeSettings,
                summary = R.string.customize_home_summary,
            )

        val UserInterfaceLanguage =
            AppClickablePreference<AppPreferences>(
                title = R.string.user_interface_language,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val SendCrashReports =
            AppSwitchPreference<AppPreferences>(
                title = R.string.send_crash_reports,
                defaultValue = true,
                getter = {
                    PreferenceManager
                        .getDefaultSharedPreferences(WholphinApplication.instance)
                        .getBoolean("acra.enable", true)
                },
                setter = { prefs, value ->
                    PreferenceManager
                        .getDefaultSharedPreferences(WholphinApplication.instance)
                        .edit {
                            putBoolean("acra.enable", value)
                        }
                    prefs.update { sendCrashReports = value }
                },
                summary = R.string.send_crash_reports_summary,
            )

        val SendAppLogs =
            AppClickablePreference<AppPreferences>(
                title = R.string.send_app_logs,
                summary = R.string.send_app_logs_summary,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val NavDrawerSwitchOnFocus =
            AppSwitchPreference<AppPreferences>(
                title = R.string.nav_drawer_switch_on_focus,
                defaultValue = true,
                getter = { it.interfacePreferences.navDrawerSwitchOnFocus },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { navDrawerSwitchOnFocus = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.nav_drawer_switch_on_focus_summary_off,
            )

        val ShowNextUpTiming =
            AppChoicePreference<AppPreferences, ShowNextUpWhen>(
                title = R.string.show_next_up_when,
                defaultValue = ShowNextUpWhen.END_OF_PLAYBACK,
                getter = { it.playbackPreferences.showNextUpWhen },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { showNextUpWhen = value }
                },
                displayValues = R.array.show_next_up_when_options,
                indexToValue = { ShowNextUpWhen.forNumber(it) },
                valueToIndex = { if (it != ShowNextUpWhen.UNRECOGNIZED) it.number else 0 },
            )

        val ShowClock =
            AppSwitchPreference<AppPreferences>(
                title = R.string.show_clock,
                defaultValue = true,
                getter = { it.interfacePreferences.showClock },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { showClock = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val BackdropStylePref =
            AppChoicePreference<AppPreferences, BackdropStyle>(
                title = R.string.backdrop_display,
                defaultValue = BackdropStyle.BACKDROP_DYNAMIC_COLOR,
                getter = { it.interfacePreferences.backdropStyle },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { backdropStyle = value }
                },
                displayValues = R.array.backdrop_style_options,
                indexToValue = { BackdropStyle.forNumber(it) },
                valueToIndex = { if (it != BackdropStyle.UNRECOGNIZED) it.number else 0 },
            )

        val ManageMedia =
            AppSwitchPreference<AppPreferences>(
                title = R.string.show_media_management,
                defaultValue = false,
                getter = { it.interfacePreferences.enableMediaManagement },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences { enableMediaManagement = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val OneClickPause =
            AppSwitchPreference<AppPreferences>(
                title = R.string.one_click_pause,
                defaultValue = false,
                getter = { it.playbackPreferences.oneClickPause },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { oneClickPause = value }
                },
                summaryOn =
                    if (com.github.damontecres.wholphin.ui.components.isPhoneLayout()) {
                        R.string.one_click_pause_summary_on_phone
                    } else {
                        R.string.one_click_pause_summary_on
                    },
                summaryOff = R.string.disabled,
            )

        val SubtitleStyle =
            AppDestinationPreference<AppPreferences>(
                title = R.string.subtitle_style,
                destination = Destination.SubtitleSettings(false),
            )

        val RefreshRateSwitching =
            AppSwitchPreference<AppPreferences>(
                title = R.string.refresh_rate_switching,
                defaultValue = false,
                getter = { it.playbackPreferences.refreshRateSwitching },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        if (!value) resolutionSwitching = false
                        refreshRateSwitching = value
                    }
                },
                summaryOn = R.string.automatic,
                summaryOff = R.string.disabled,
            )

        val ResolutionSwitching =
            AppSwitchPreference<AppPreferences>(
                title = R.string.resolution_switching,
                defaultValue = false,
                getter = { it.playbackPreferences.resolutionSwitching },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences {
                        if (value) refreshRateSwitching = true
                        resolutionSwitching = value
                    }
                },
                summaryOn = R.string.automatic,
                summaryOff = R.string.disabled,
            )

        val PlayerBackendPref =
            AppChoicePreference<AppPreferences, PlayerBackend>(
                title = R.string.player_backend,
                defaultValue = PlayerBackend.EXO_PLAYER,
                getter = { it.playbackPreferences.playerBackend },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { playerBackend = value }
                },
                displayValues = R.array.player_backend_options,
                subtitles = R.array.player_backend_options_subtitles,
                indexToValue = { PlayerBackend.forNumber(it) ?: PlayerBackend.EXO_PLAYER },
                valueToIndex = { if (it != PlayerBackend.UNRECOGNIZED) it.number else PlayerBackend.EXO_PLAYER.number },
            )

        val ExternalPlayerApp =
            AppStringPreference<AppPreferences>(
                title = R.string.external_player,
                defaultValue = "",
                getter = { it.playbackPreferences.externalPlayer },
                setter = { prefs, value ->
                    prefs.updatePlaybackPreferences { externalPlayer = value }
                },
                summary = null,
            )

        val ExoPlayerSettings =
            AppDestinationPreference<AppPreferences>(
                title = R.string.exoplayer_options,
                destination = Destination.Settings(PreferenceScreenOption.EXO_PLAYER),
            )

        val MpvSettings =
            AppDestinationPreference<AppPreferences>(
                title = R.string.mpv_options,
                destination = Destination.Settings(PreferenceScreenOption.MPV),
            )

        val HdrFormatSettings =
            AppDestinationPreference<AppPreferences>(
                title = R.string.hdr_formats,
                destination = Destination.Settings(PreferenceScreenOption.HDR_FORMATS),
            )

        val MpvHardwareDecoding =
            AppSwitchPreference<AppPreferences>(
                title = R.string.mpv_hardware_decoding,
                defaultValue = true,
                getter = { it.playbackPreferences.mpvOptions.enableHardwareDecoding },
                setter = { prefs, value ->
                    prefs.updateMpvOptions { enableHardwareDecoding = value }
                },
                summary = R.string.disable_if_crash,
            )

        val MpvGpuNext =
            AppSwitchPreference<AppPreferences>(
                title = R.string.mpv_use_gpu_next,
                defaultValue = false,
                getter = { it.playbackPreferences.mpvOptions.useGpuNext },
                setter = { prefs, value ->
                    prefs.updateMpvOptions { useGpuNext = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val MpvConfFile =
            AppClickablePreference<AppPreferences>(
                title = R.string.mpv_conf,
                summary = null,
            )

        val DebugLogging =
            AppSwitchPreference<AppPreferences>(
                title = R.string.verbose_logging,
                defaultValue = false,
                getter = { DebugLogTree.INSTANCE.enabled },
                setter = { prefs, value ->
                    DebugLogTree.INSTANCE.enabled = value
                    prefs.update { debugLogging = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val SignInAuto =
            AppSwitchPreference<AppPreferences>(
                title = R.string.sign_in_auto,
                defaultValue = true,
                getter = { it.signInAutomatically },
                setter = { prefs, value ->
                    prefs.update { signInAutomatically = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val ProtectProfilePreference =
            AppClickablePreference<AppPreferences>(
                title = R.string.profile_protection,
            )

        val ImageDiskCacheSize =
            AppSliderPreference<AppPreferences>(
                title = R.string.image_cache_size,
                defaultValue = 200,
                min = 25,
                max = 1_000,
                interval = 25,
                getter = {
                    it.advancedPreferences.imageDiskCacheSizeBytes / MEGA_BIT
                },
                setter = { prefs, value ->
                    prefs.updateAdvancedPreferences {
                        imageDiskCacheSizeBytes = value * MEGA_BIT
                    }
                },
                summarizer = { value ->
                    if (value != null) {
                        "$value MB"
                    } else {
                        null
                    }
                },
            )

        val LiveTvShowHeader =
            AppSwitchPreference<AppPreferences>(
                title = R.string.show_details,
                defaultValue = true,
                getter = { it.interfacePreferences.liveTvPreferences.showHeader },
                setter = { prefs, value ->
                    prefs.updateLiveTvPreferences { showHeader = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )
        val LiveTvFavoriteChannelsBeginning =
            AppSwitchPreference<AppPreferences>(
                title = R.string.favorite_channels_at_beginning,
                defaultValue = true,
                getter = { it.interfacePreferences.liveTvPreferences.favoriteChannelsAtBeginning },
                setter = { prefs, value ->
                    prefs.updateLiveTvPreferences { favoriteChannelsAtBeginning = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )
        val LiveTvChannelSortByWatched =
            AppSwitchPreference<AppPreferences>(
                title = R.string.sort_channels_recently_watched,
                defaultValue = false,
                getter = { it.interfacePreferences.liveTvPreferences.sortByRecentlyWatched },
                setter = { prefs, value ->
                    prefs.updateLiveTvPreferences { sortByRecentlyWatched = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )
        val LiveTvColorCodePrograms =
            AppSwitchPreference<AppPreferences>(
                title = R.string.color_code_programs,
                defaultValue = true,
                getter = { it.interfacePreferences.liveTvPreferences.colorCodePrograms },
                setter = { prefs, value ->
                    prefs.updateLiveTvPreferences { colorCodePrograms = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val SeerrIntegration =
            AppClickablePreference<AppPreferences>(
                title = R.string.seerr_integration,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        /**
         * The optional TMDB key that powers the trending shelf.
         *
         * A plain string preference, like the external player command: this is local
         * configuration rather than an account, and it never leaves the device except as a
         * request to TMDB. The summary is a fixed description, so the key itself is never
         * echoed back onto the settings screen.
         */
        val TmdbApiKey =
            AppStringPreference<AppPreferences>(
                title = R.string.tmdb_api_key,
                defaultValue = "",
                getter = { it.interfacePreferences.tmdbApiKey },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences {
                        tmdbApiKey = value.trim()
                    }
                },
                summary = R.string.tmdb_api_key_summary,
            )

        /**
         * The personal stream server, used to play a requested title before Jellyfin has it.
         *
         * Local configuration like the TMDB key: the address never leaves the device except as a
         * request to that address. The summary is fixed, so the address is not echoed back.
         */
        val StreamServerUrl =
            AppStringPreference<AppPreferences>(
                title = R.string.stream_server_url,
                defaultValue = "",
                getter = { it.interfacePreferences.streamServerUrl },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences {
                        streamServerUrl = value.trim().trimEnd('/')
                    }
                },
                summary = R.string.stream_server_url_summary,
            )

        /**
         * The household Streamystats address, used read-only for learned end-of-video picks.
         *
         * Local configuration like the TMDB key: the address never leaves the device except as a
         * request to that address. The summary is fixed, so the address is not echoed back.
         */
        val StreamystatsUrl =
            AppStringPreference<AppPreferences>(
                title = R.string.streamystats_url,
                defaultValue = "",
                getter = { it.interfacePreferences.streamystatsUrl },
                setter = { prefs, value ->
                    prefs.updateInterfacePreferences {
                        streamystatsUrl = value.trim().trimEnd('/')
                    }
                },
                summary = R.string.streamystats_url_summary,
            )

        val QuickConnect =
            AppClickablePreference<AppPreferences>(
                title = R.string.quick_connect,
                summary = R.string.quick_connect_summary,
                getter = { },
                setter = { prefs, _ -> prefs },
            )

        val SlideshowDuration =
            AppSliderPreference<AppPreferences>(
                title = R.string.slideshow_duration,
                defaultValue = 5_000,
                min = 1_000,
                max = 30.seconds.inWholeMilliseconds,
                interval = 250,
                getter = {
                    it.photoPreferences.slideshowDuration
                },
                setter = { prefs, value ->
                    prefs.updatePhotoPreferences {
                        slideshowDuration = value
                    }
                },
                summarizer = { value ->
                    if (value != null) {
                        val seconds = value / 1000.0
                        WholphinApplication.instance.resources.getString(
                            R.string.decimal_seconds,
                            seconds,
                        )
                    } else {
                        null
                    }
                },
            )

        val SlideshowPlayVideos =
            AppSwitchPreference<AppPreferences>(
                title = R.string.play_videos_during_slideshow,
                defaultValue = false,
                getter = { it.photoPreferences.slideshowPlayVideos },
                setter = { prefs, value ->
                    prefs.updatePhotoPreferences { slideshowPlayVideos = value }
                },
                summaryOn = R.string.enabled,
                summaryOff = R.string.disabled,
            )

        val ScreensaverSettings =
            AppDestinationPreference<AppPreferences>(
                title = R.string.screensaver_settings,
                destination = Destination.Settings(PreferenceScreenOption.SCREENSAVER),
            )

    }
}

/**
 * The main settings sections, in the same order for every look.
 *
 * One list keeps the television layout predictable: Watch, Live TV, Look & Feel, Home, Household,
 * Discovery and System. The old split gave Glass and Classic fewer sections than Expressive, which
 * hid Live TV settings entirely unless Expressive was on and made the same setting sit in a
 * different place depending on the look.
 */
val basicPreferences =
    listOf(
        PreferenceGroup(
            title = R.string.settings_watch,
            description = R.string.settings_group_watch,
            preferences =
                listOf(
                    AppPreference.SkipForward,
                    AppPreference.SkipBack,
                    AppPreference.SkipBackOnResume,
                    AppPreference.PlayThemeMusic,
                    AppPreference.AllowTranscoding,
                    AppPreference.SubtitleStyle,
                    AppPreference.ScreensaverSettings,
                    AppPreference.ShowNextUpTiming,
                    AppPreference.AutoPlayNextUp,
                    AppPreference.AutoPlayNextDelay,
                    AppPreference.PassOutProtection,
                ),
        ),
        PreferenceGroup(
            title = R.string.settings_live_tv,
            description = R.string.settings_group_live_tv,
            preferences =
                listOf(
                    AppPreference.LiveTvShowHeader,
                    AppPreference.LiveTvFavoriteChannelsBeginning,
                    AppPreference.LiveTvChannelSortByWatched,
                    AppPreference.LiveTvColorCodePrograms,
                ),
        ),
        PreferenceGroup(
            title = R.string.settings_look_feel,
            description = R.string.settings_group_look_feel,
            preferences =
                listOf(
                    AppPreference.Look,
                    AppPreference.ThemeColors,
                    AppPreference.LivingRoom,
                    AppPreference.ShowLogos,
                    AppPreference.BackdropStylePref,
                    AppPreference.DisplayTogglesPref,
                    AppPreference.RememberSelectedTab,
                    AppPreference.ShowClock,
                ),
            conditionalPreferences =
                listOf(
                    ConditionalPreferences(
                        condition = { it.interfacePreferences.liquidGlass },
                        preferences =
                            listOf(
                                AppPreference.TopBarHome,
                                AppPreference.TopBarNowPlaying,
                                AppPreference.TopBarSearch,
                                AppPreference.TopBarSettings,
                                AppPreference.TopBarProfile,
                            ),
                    ),
                    // Contrast only drives the theme tables in the Expressive look, so it is
                    // hidden in Glass and Classic instead of offering a setting that does nothing.
                    ConditionalPreferences(
                        condition = { it.interfacePreferences.materialExpressive },
                        preferences = listOf(AppPreference.Contrast),
                    ),
                    // App-wide snow and lights are part of the Christmas theme only.
                    ConditionalPreferences(
                        condition = { it.interfacePreferences.appThemeColors == AppThemeColors.CHRISTMAS },
                        preferences =
                            listOf(
                                AppPreference.ChristmasSnow,
                                AppPreference.ChristmasLights,
                            ),
                    ),
                ),
        ),
        PreferenceGroup(
            title = R.string.home,
            description = R.string.settings_group_home,
            preferences =
                listOf(
                    AppPreference.CustomizeHome,
                    AppPreference.UserPinnedNavDrawerItems,
                ),
        ),
        PreferenceGroup(
            title = R.string.settings_household,
            description = R.string.settings_group_household,
            preferences =
                listOf(
                    AppPreference.UserProfileSettings,
                    AppPreference.ProtectProfilePreference,
                    AppPreference.SignInAuto,
                    AppPreference.UserInterfaceLanguage,
                ),
        ),
        // Discovery is in the name: Seerr and TMDB are the only rows that reach outside the
        // server, and they sit below everything that plays what is already here.
        PreferenceGroup(
            title = R.string.discovery,
            description = R.string.settings_group_discovery,
            preferences =
                buildList {
                    if (BuildConfig.DISCOVER_ENABLED) {
                        add(AppPreference.SeerrEnabled)
                        add(AppPreference.SeerrIntegration)
                    }
                    add(AppPreference.TmdbApiKey)
                    add(AppPreference.StreamServerUrl)
                    add(AppPreference.StreamystatsUrl)
                },
        ),
        PreferenceGroup(
            title = R.string.settings_system,
            description = R.string.settings_group_system,
                            preferences =
                    listOf(
                        AppPreference.InstalledVersion,
                        AppPreference.ExportSettings,
                        AppPreference.ImportSettings,
                        AppPreference.BugReports,
                        AppPreference.AdvancedSettings,
                    ),
        ),
    )

private val ExoPlayerSettings =
    listOf(
        AppPreference.FfmpegPreference,
        AppPreference.DownMixStereo,
        AppPreference.Ac3Supported,
        AppPreference.AssSubtitleMode,
        AppPreference.DirectPlayPgs,
        AppPreference.DecodeAv1,
        AppPreference.HdrFormatSettings,
    )

private val HdrFormatSettings =
    listOf(
        AppPreference.Hdr10Override,
        AppPreference.Hdr10PlusOverride,
        AppPreference.DoviProfile5Override,
        AppPreference.DoviProfile7Override,
        AppPreference.DoviProfile8Override,
    )

val ExoPlayerPreferences =
    listOf(
        PreferenceGroup(
            title = R.string.exoplayer_options,
            preferences = ExoPlayerSettings,
        ),
    )

val HdrFormatPreferences =
    listOf(
        PreferenceGroup(
            title = R.string.hdr_formats,
            preferences = HdrFormatSettings,
        ),
    )

private val MpvSettings =
    listOf(
        AppPreference.MpvHardwareDecoding,
        AppPreference.MpvGpuNext,
        AppPreference.MpvConfFile,
    )

val MpvPreferences =
    listOf(
        PreferenceGroup(
            title = R.string.mpv_options,
            preferences = MpvSettings,
        ),
    )

val SkipSegmentPreferences =
    listOf(
        PreferenceGroup(
            title = R.string.skip,
            preferences =
                listOf(
                    AppPreference.SkipIntros,
                    AppPreference.SkipOutros,
                    AppPreference.SkipCommercials,
                    AppPreference.SkipPreviews,
                    AppPreference.SkipRecaps,
                ),
        ),
    )

val advancedPreferences =
    buildList {
        add(
            PreferenceGroup(
                title = R.string.ui_interface,
                preferences =
                    listOf(
                        AppPreference.ManageMedia,
                        // Temporarily disabled, see https://github.com/damontecres/Wholphin/pull/127#issuecomment-3478058418
//                    AppPreference.NavDrawerSwitchOnFocus,
                        AppPreference.SlideshowDuration,
                        AppPreference.SlideshowPlayVideos,
                    ),
            ),
        )
        add(
            PreferenceGroup(
                title = R.string.playback,
                preferences =
                    listOf(
                        AppPreference.OneClickPause,
                        AppPreference.ControllerTimeout,
                        AppPreference.CinemaMode,
                        AppPreference.GlobalContentScale,
                        AppPreference.SkipSegments,
                        AppPreference.DpadSeekModePref,
                        AppPreference.MaxResolutionPref,
                        AppPreference.MaxBitrate,
                        AppPreference.RefreshRateSwitching,
                        AppPreference.ResolutionSwitching,
                        AppPreference.PlaybackDebugInfo,
                    ),
            ),
        )
        add(
            PreferenceGroup(
                title = R.string.player_backend,
                preferences = listOf(AppPreference.PlayerBackendPref),
                conditionalPreferences =
                    listOf(
                        ConditionalPreferences(
                            { it.playbackPreferences.playerBackend == PlayerBackend.EXO_PLAYER },
                            ExoPlayerSettings,
                        ),
                        ConditionalPreferences(
                            { it.playbackPreferences.playerBackend == PlayerBackend.MPV },
                            MpvSettings,
                        ),
                        ConditionalPreferences(
                            { it.playbackPreferences.playerBackend == PlayerBackend.PREFER_MPV },
                            listOf(
                                AppPreference.ExoPlayerSettings,
                                AppPreference.MpvSettings,
                            ),
                        ),
                        ConditionalPreferences(
                            { it.playbackPreferences.playerBackend == PlayerBackend.EXTERNAL_PLAYER },
                            listOf(AppPreference.ExternalPlayerApp),
                        ),
                    ),
            ),
        )
        if (UpdateChecker.ACTIVE) {
            add(
                PreferenceGroup(
                    title = R.string.updates,
                    preferences =
                        listOf(
                            AppPreference.AutoCheckForUpdates,
                            AppPreference.UpdateUrl,
                        ),
                ),
            )
        }
        add(
            PreferenceGroup(
                title = R.string.more,
                preferences =
                    listOf(
                        AppPreference.QuickConnect,
                        AppPreference.SendAppLogs,
                        AppPreference.SendCrashReports,
                        AppPreference.DebugLogging,
                        AppPreference.ImageDiskCacheSize,
                        AppPreference.ClearImageCache,
                        ExperimentalPreference.Enable,
                        AppPreference.OssLicenseInfo,
                    ),
                conditionalPreferences =
                    listOf(
                        ConditionalPreferences(
                            condition = { it.experimentalPreferences.enabled },
                            preferences = listOf(ExperimentalPreference.ExperimentalSettings),
                        ),
                    ),
            ),
        )
    }

val liveTvPreferences =
    listOf(
        AppPreference.LiveTvShowHeader,
        AppPreference.LiveTvFavoriteChannelsBeginning,
        AppPreference.LiveTvChannelSortByWatched,
        AppPreference.LiveTvColorCodePrograms,
    )

val screensaverPreferences =
    listOf(
        PreferenceGroup(
            title = R.string.screensaver,
            preferences =
                listOf(
                    ScreensaverPreference.Enabled,
                    ScreensaverPreference.StartDelay,
                    ScreensaverPreference.Duration,
                    ScreensaverPreference.ShowClock,
                    ScreensaverPreference.Animate,
                    ScreensaverPreference.MaxAge,
                    ScreensaverPreference.ItemTypes,
                    ScreensaverPreference.Start,
                ),
        ),
        PreferenceGroup(
            title = R.string.dim_screen,
            preferences =
                listOf(
                    ScreensaverPreference.DimToggle,
                    ScreensaverPreference.DimPercentage,
                ),
        ),
    )

data class AppSwitchPreference<Pref>(
    @get:StringRes override val title: Int,
    override val defaultValue: Boolean,
    override val getter: (prefs: Pref) -> Boolean,
    override val setter: (prefs: Pref, value: Boolean) -> Pref,
    val validator: (prefs: Pref, value: Boolean) -> PreferenceValidation = { _, _ -> PreferenceValidation.Valid },
    @param:StringRes val summary: Int? = null,
    @param:StringRes val summaryOn: Int? = null,
    @param:StringRes val summaryOff: Int? = null,
) : AppPreference<Pref, Boolean> {
    override fun validate(
        prefs: Pref,
        value: Boolean,
    ): PreferenceValidation = validator.invoke(prefs, value)

    override fun summary(
        context: Context,
        value: Boolean?,
    ): String? =
        when {
            summaryOn != null && value == true -> context.getString(summaryOn)
            summaryOff != null && value == false -> context.getString(summaryOff)
            else -> summary?.let { context.getString(summary) }
        }
}

open class AppStringPreference<Pref>(
    @param:StringRes override val title: Int,
    override val defaultValue: String,
    override val getter: (Pref) -> String,
    override val setter: (Pref, String) -> Pref,
    @param:StringRes val summary: Int?,
) : AppPreference<Pref, String> {
    override fun summary(
        context: Context,
        value: String?,
    ): String? = summary?.let { context.getString(it) } ?: value
}

data class AppChoicePreference<Pref, T>(
    @param:StringRes override val title: Int,
    override val defaultValue: T,
    @param:ArrayRes val displayValues: Int,
    val indexToValue: (index: Int) -> T,
    val valueToIndex: (T) -> Int,
    override val getter: (prefs: Pref) -> T,
    override val setter: (prefs: Pref, value: T) -> Pref,
    @param:StringRes val summary: Int? = null,
    @param:ArrayRes val subtitles: Int? = null,
) : AppPreference<Pref, T>

data class AppMultiChoicePreference<Pref, T>(
    @param:StringRes override val title: Int,
    override val defaultValue: List<T>,
    val allValues: List<T>,
    @param:ArrayRes val displayValues: Int,
    override val getter: (prefs: Pref) -> List<T>,
    override val setter: (prefs: Pref, value: List<T>) -> Pref,
    @param:StringRes val summary: Int? = null,
    @param:ArrayRes val displayValuesSubtitles: Int? = null,
) : AppPreference<Pref, List<T>>

data class AppClickablePreference<Pref>(
    @param:StringRes override val title: Int,
    override val defaultValue: Unit = Unit,
    override val getter: (prefs: Pref) -> Unit = { },
    override val setter: (prefs: Pref, value: Unit) -> Pref = { prefs, _ -> prefs },
    @param:StringRes val summary: Int? = null,
) : AppPreference<Pref, Unit> {
    override fun summary(
        context: Context,
        value: Unit?,
    ): String? = summary?.let { context.getString(it) }
}

data class AppDestinationPreference<Pref>(
    @param:StringRes override val title: Int,
    override val defaultValue: Unit = Unit,
    override val getter: (prefs: Pref) -> Unit = { },
    override val setter: (prefs: Pref, value: Unit) -> Pref = { prefs, _ -> prefs },
    @param:StringRes val summary: Int? = null,
    val destination: Destination,
) : AppPreference<Pref, Unit> {
    override fun summary(
        context: Context,
        value: Unit?,
    ): String? = summary?.let { context.getString(it) }
}

class AppSliderPreference<Pref>(
    @param:StringRes override val title: Int,
    override val defaultValue: Long,
    /**
     * Minimum value for the slider. Similar to [defaultValue], this is for UI purposes only
     */
    val min: Long = 0,
    /**
     * Max value for the slider. Similar to [defaultValue], this is for UI purposes only
     */
    val max: Long = 100,
    val interval: Int = 1,
    override val getter: (prefs: Pref) -> Long,
    override val setter: (prefs: Pref, value: Long) -> Pref,
    @param:StringRes val summary: Int? = null,
    val summarizer: ((Long?) -> String?)? = null,
) : AppPreference<Pref, Long> {
    override fun summary(
        context: Context,
        value: Long?,
    ): String? =
        summarizer?.invoke(value)
            ?: summary?.let { context.getString(it) }
            ?: value?.toString()
}
