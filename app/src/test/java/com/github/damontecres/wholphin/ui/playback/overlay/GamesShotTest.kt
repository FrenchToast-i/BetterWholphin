package com.github.damontecres.wholphin.ui.playback.overlay

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.LiveGame
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import io.mockk.mockk
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

/**
 * Renders the player's game strip at television size and writes a PNG.
 *
 * The strip only appears over a live sports channel, which needs a tuner and a guide to reach, so
 * this is how its density and its cards are judged without one: four games, one of them the
 * channel on the screen, on a smoked deck.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class GamesShotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun render() {
        val imageUrlService = mockk<ImageUrlService>(relaxed = true)
        val now = LocalDateTime.of(2026, 11, 22, 16, 12)
        val currentId = UUID.randomUUID()

        fun game(
            name: String,
            channel: String,
            startMinutes: Long,
            endMinutes: Long,
            id: UUID = UUID.randomUUID(),
        ) = LiveGame(
            channelId = id,
            title = name,
            channelName = channel,
            start = now.plusMinutes(startMinutes),
            end = now.plusMinutes(endMinutes),
        )

        val games =
            listOf(
                game("Chiefs at Bills", "NFL 01", -72, 108, currentId),
                game("Cowboys at Eagles", "NFL 02", -55, 125),
                game("49ers at Rams", "NFL 03", -30, 150),
                game("Ravens at Steelers", "NFL 04", -12, 168),
                game("Packers at Lions", "NFL 05", 0, 180),
            )

        compose.setContent {
            WholphinTheme(liquidGlass = true) {
                CompositionLocalProvider(
                    LocalLiquidGlass provides true,
                    LocalImageUrlService provides imageUrlService,
                ) {
                    Box(
                        Modifier
                            .background(Color(0xFF14161C))
                            .fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        GamesOverlay(
                            games = games,
                            currentChannelId = currentId,
                            onSelectGame = {},
                            onClose = {},
                            controllerViewState = ControllerViewState(5_000L, true),
                            now = now,
                            modifier =
                                Modifier
                                    .padding(8.dp)
                                    .fillMaxWidth(),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        Assert.assertTrue(bitmap.width >= 900)
        Assert.assertTrue(bitmap.height >= 500)
        File("/tmp/games_shot.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
