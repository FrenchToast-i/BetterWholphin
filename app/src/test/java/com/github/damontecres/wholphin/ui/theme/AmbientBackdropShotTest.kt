package com.github.damontecres.wholphin.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.preferences.AppThemeColors
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Renders all nine themed ambient backgrounds into one contact sheet so the palette, scene and
 * legibility of each can be judged together. Run with:
 * `./gradlew :app:testDefaultDebugUnitTest --tests "*AmbientBackdropShotTest*"`.
 * The PNG is written to the JVM temp folder and `/tmp/ambient_themes.png`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class AmbientBackdropShotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun renderAllThemes() {
        val bitmap =
            render("ambient_themes.png") {
                val themes = AppThemeColors.entries.filterNot { it == AppThemeColors.UNRECOGNIZED }
                Column(Modifier.fillMaxSize().background(Color.Black)) {
                    themes.chunked(3).forEach { row ->
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            row.forEach { theme ->
                                WholphinTheme(appThemeColors = theme, liquidGlass = false) {
                                    Box(Modifier.weight(1f).fillMaxHeight()) {
                                        WholphinAmbientBackground()
                                        Text(
                                            text = theme.name,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        assertEachCellIsRichAndDistinct(bitmap)
    }

    @Test
    fun renderPurpleFull() {
        render("ambient_purple.png") {
            WholphinTheme(appThemeColors = AppThemeColors.PURPLE, liquidGlass = false) {
                WholphinAmbientBackground()
            }
        }
    }

    @Test
    fun reducedMotionKeepsStillFrame() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WholphinTheme(appThemeColors = AppThemeColors.PURPLE, liquidGlass = false) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    WholphinAmbientBackground()
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        val first = compose.onRoot().captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(4_000L)
        compose.waitForIdle()
        val second = compose.onRoot().captureToImage().asAndroidBitmap()
        Assert.assertTrue("reduced motion still changes the frame", first.sameAs(second))
    }

    /**
     * Stops a blank, flat or duplicated scene from passing as a screenshot.
     *
     * Each cell must have real contrast and many colours, and the nine mean colours must differ:
     * a scene that stops drawing or a new theme copied from an old one fails here, not only in a
     * visual review.
     */
    private fun assertEachCellIsRichAndDistinct(bitmap: Bitmap) {
        val cellW = bitmap.width / 3
        val cellH = bitmap.height / 3
        val means = ArrayList<DoubleArray>(9)
        for (row in 0 until 3) {
            for (col in 0 until 3) {
                val cell = row * 3 + col
                var sumR = 0L
                var sumG = 0L
                var sumB = 0L
                var sumLum = 0.0
                var sumLumSq = 0.0
                var count = 0L
                val colours = HashSet<Int>()
                // Skip the top-left label strip and the outer border so the text and edges do not
                // count towards the scene's own variety.
                var y = row * cellH + 20
                while (y < (row + 1) * cellH) {
                    var x = col * cellW + 8
                    while (x < (col + 1) * cellW - 8) {
                        val pixel = bitmap.getPixel(x, y)
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        sumR += r
                        sumG += g
                        sumB += b
                        val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
                        sumLum += lum
                        sumLumSq += lum * lum
                        colours.add(pixel and 0xF8F8F8)
                        count++
                        x += 4
                    }
                    y += 4
                }
                val meanR = sumR.toDouble() / count
                val meanG = sumG.toDouble() / count
                val meanB = sumB.toDouble() / count
                means.add(doubleArrayOf(meanR, meanG, meanB))
                val meanLum = sumLum / count
                val deviation = sqrt((sumLumSq / count - meanLum * meanLum).coerceAtLeast(0.0))
                Assert.assertTrue("cell $cell is flat: stddev $deviation", deviation > 8.0)
                Assert.assertTrue("cell $cell has too few colours: ${colours.size}", colours.size > 100)
                Assert.assertTrue("cell $cell is too dark", meanR + meanG + meanB > 30.0)
            }
        }
        for (i in 0 until 9) {
            for (j in i + 1 until 9) {
                val distance =
                    abs(means[i][0] - means[j][0]) +
                        abs(means[i][1] - means[j][1]) +
                        abs(means[i][2] - means[j][2])
                Assert.assertTrue("cells $i and $j look the same (distance $distance)", distance > 12.0)
            }
        }
    }

    private fun render(
        name: String,
        content: @Composable () -> Unit,
    ): Bitmap {
        compose.mainClock.autoAdvance = false
        compose.setContent(content)
        compose.mainClock.advanceTimeBy(9_000L)
        compose.waitForIdle()

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        Assert.assertTrue(bitmap.width >= 900)
        Assert.assertTrue(bitmap.height >= 500)
        val dirs =
            listOfNotNull(
                System.getProperty("java.io.tmpdir")?.let { File(it) },
                File("/tmp"),
            ).distinctBy { dir ->
                runCatching { dir.canonicalPath }.getOrDefault(dir.path)
            }
        dirs.forEach { dir ->
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                File(dir, name).outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
        return bitmap
    }
}
