package com.github.damontecres.wholphin.ui.theme

import com.github.damontecres.wholphin.data.model.CollectionFolderFilter
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.preferences.ChristmasSnowLevel
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.nav.Destination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class AppChristmasEffectsTest {
    @Test
    fun `snow levels grow gently and stay bounded`() {
        val low = snowVisual(ChristmasSnowLevel.CHRISTMAS_SNOW_LOW)
        val medium = snowVisual(ChristmasSnowLevel.CHRISTMAS_SNOW_MEDIUM)
        val high = snowVisual(ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH)

        assertTrue(low.count < medium.count && medium.count < high.count)
        assertTrue(high.count <= 64)
        assertTrue(high.alpha <= 0.62f)
        assertTrue(high.front <= 0.48f)
        assertEquals(medium, snowVisual(ChristmasSnowLevel.UNRECOGNIZED))
    }

    @Test
    fun `app decorations show only for the Christmas theme and never over a player`() {
        assertTrue(shouldShowAppChristmasEffects(AppThemeColors.CHRISTMAS, Destination.Home()))
        assertTrue(shouldShowAppChristmasEffects(AppThemeColors.CHRISTMAS, Destination.Search()))
        assertTrue(shouldShowAppChristmasEffects(AppThemeColors.CHRISTMAS, Destination.UserAppPreferences))
        assertTrue(shouldShowAppChristmasEffects(AppThemeColors.CHRISTMAS, null))

        assertFalse(shouldShowAppChristmasEffects(AppThemeColors.PURPLE, Destination.Home()))
        assertFalse(
            shouldShowAppChristmasEffects(
                AppThemeColors.CHRISTMAS,
                Destination.Playback(UUID.randomUUID(), 0L),
            ),
        )
        assertFalse(
            shouldShowAppChristmasEffects(
                AppThemeColors.CHRISTMAS,
                Destination.PlaybackStream("https://example.invalid/stream", null, "Title"),
            ),
        )
        assertFalse(
            shouldShowAppChristmasEffects(
                AppThemeColors.CHRISTMAS,
                Destination.PlaybackList(UUID.randomUUID()),
            ),
        )
        assertFalse(shouldShowAppChristmasEffects(AppThemeColors.CHRISTMAS, Destination.NowPlaying))
        assertFalse(shouldShowAppChristmasEffects(AppThemeColors.CHRISTMAS, Destination.MultiView()))
        assertFalse(
            shouldShowAppChristmasEffects(
                AppThemeColors.CHRISTMAS,
                Destination.Slideshow(
                    parentId = UUID.randomUUID(),
                    index = 0,
                    filter = CollectionFolderFilter(),
                    sortAndDirection = SortAndDirection.DEFAULT,
                    recursive = false,
                    startSlideshow = false,
                ),
            ),
        )
    }

    @Test
    fun `player surfaces are flagged for the shell and the dressing`() {
        assertTrue(Destination.Playback(UUID.randomUUID(), 0L).isPlayerSurface)
        assertTrue(Destination.PlaybackStream("https://example.invalid/stream", null, "Title").isPlayerSurface)
        assertTrue(Destination.PlaybackList(UUID.randomUUID()).isPlayerSurface)
        assertTrue(Destination.MultiView().isPlayerSurface)
        assertTrue(Destination.NowPlaying.isPlayerSurface)
        assertTrue(
            Destination.Slideshow(
                parentId = null,
                index = 0,
                filter = CollectionFolderFilter(),
                sortAndDirection = SortAndDirection.DEFAULT,
                recursive = false,
                startSlideshow = true,
            ).isPlayerSurface,
        )
        assertFalse(Destination.Home().isPlayerSurface)
        assertFalse(Destination.Search().isPlayerSurface)
        assertFalse(Destination.UserAppPreferences.isPlayerSurface)
    }
}
