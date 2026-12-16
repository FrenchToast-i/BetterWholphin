package com.github.damontecres.wholphin.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.cards.ViewMoreCard
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.LoadingGlyph
import com.github.damontecres.wholphin.ui.components.Tab
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.components.glassDialogSurface
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the classic Material 3 Expressive theme and Liquid Glass at television size and writes
 * PNGs to the temp folder, so the new shapes, type, loading marks and glass fallbacks can be
 * judged without an emulator or a Jellyfin server. Not an assertion-based test: the layout is the
 * artifact; the size checks only catch a collapsed composition.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class ExpressiveShotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun renderShot(
        name: String,
        content: @Composable () -> Unit,
    ) {
        // Drive the clock by hand: the loading indicators and the live mark loop forever, so the
        // shot needs a known frame instead of waiting for an idle that never comes.
        compose.mainClock.autoAdvance = false
        compose.setContent(content)
        compose.mainClock.advanceTimeBy(600L)
        compose.waitForIdle()

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        // A blank or collapsed composition still "captures": the size is the smoke check that
        // the controls laid out at television size.
        Assert.assertTrue(bitmap.width >= 900)
        Assert.assertTrue(bitmap.height >= 500)
        savePng(bitmap, name)
    }

    private fun savePng(
        bitmap: Bitmap,
        name: String,
    ) {
        // The JVM on Windows does not map "/tmp" to Git Bash's temp folder, so write to the
        // JVM temp directory (the usual /tmp) and, when it is a different directory, to /tmp.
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
    }

    @Test
    fun renderExpressive() {
        renderShot("expressive_shot.png") {
            WholphinTheme(liquidGlass = false, materialExpressive = true) {
                CompositionLocalProvider(
                    LocalLiquidGlass provides false,
                    LocalMaterialExpressive provides true,
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                ) {
                    val focusedTabSource = remember { MutableInteractionSource() }
                    val focusedButtonSource = remember { MutableInteractionSource() }
                    LaunchedEffect(Unit) {
                        // Wait one frame so the focus collectors are subscribed before the
                        // synthetic focus events fire; otherwise replay-less flows drop them.
                        withFrameNanos { }
                        focusedTabSource.emit(FocusInteraction.Focus())
                        focusedButtonSource.emit(FocusInteraction.Focus())
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(24.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Tab(
                                    title = "Home",
                                    selected = true,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = remember { MutableInteractionSource() },
                                )
                                Tab(
                                    title = "Shows",
                                    selected = false,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = focusedTabSource,
                                )
                                Tab(
                                    title = "Movies",
                                    selected = false,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = remember { MutableInteractionSource() },
                                )
                                Spacer(Modifier.size(12.dp))
                                LiveMaterialShape()
                                Text("LIVE", style = MaterialTheme.typography.labelLarge)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {},
                                    interactionSource = focusedButtonSource,
                                ) { Text("Focused") }
                                Button(onClick = {}) { Text("Play") }
                                Button(onClick = {}, enabled = false) { Text("Disabled") }
                                TextButton(onClick = {}) { Text("Options") }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgress(Modifier.size(56.dp))
                                LoadingGlyph()
                                Box(
                                    Modifier
                                        .size(width = 300.dp, height = 104.dp)
                                        .glassDialogSurface(classicElevation = 3.dp),
                                ) {
                                    Column(Modifier.padding(20.dp)) {
                                        Text(
                                            "Expressive dialog",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            "28dp panel, tonal surface, spring entrance",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                ViewMoreCard(
                                    onClick = {},
                                    onLongClick = {},
                                    size = DpSize(width = 112.dp, height = 168.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "Material 3 Expressive",
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                    Text(
                                        "Roboto Flex, tonal surfaces, spring motion",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun renderClassic() {
        renderShot("classic_shot.png") {
            WholphinTheme(liquidGlass = false, materialExpressive = false) {
                CompositionLocalProvider(
                    LocalLiquidGlass provides false,
                    LocalMaterialExpressive provides false,
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                ) {
                    val focusedTabSource = remember { MutableInteractionSource() }
                    val focusedButtonSource = remember { MutableInteractionSource() }
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        focusedTabSource.emit(FocusInteraction.Focus())
                        focusedButtonSource.emit(FocusInteraction.Focus())
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(24.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Tab(
                                    title = "Home",
                                    selected = true,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = remember { MutableInteractionSource() },
                                )
                                Tab(
                                    title = "Shows",
                                    selected = false,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = focusedTabSource,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {},
                                    interactionSource = focusedButtonSource,
                                ) { Text("Focused") }
                                Button(onClick = {}) { Text("Play") }
                                TextButton(onClick = {}) { Text("Options") }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgress(Modifier.size(56.dp))
                                LoadingGlyph()
                                ViewMoreCard(
                                    onClick = {},
                                    onLongClick = {},
                                    size = DpSize(width = 112.dp, height = 168.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "Classic Material 3",
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                    Text(
                                        "Baseline shapes, type and motion",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun renderGlass() {
        renderShot("glass_shot.png") {
            WholphinTheme(liquidGlass = true, materialExpressive = false) {
                CompositionLocalProvider(
                    LocalLiquidGlass provides true,
                    LocalMaterialExpressive provides false,
                    LocalContentColor provides Color.White,
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color(0xFF10141A))
                            .padding(24.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Tab(
                                    title = "Home",
                                    selected = true,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = remember { MutableInteractionSource() },
                                )
                                Tab(
                                    title = "Shows",
                                    selected = false,
                                    rowActive = true,
                                    onClick = {},
                                    interactionSource = remember { MutableInteractionSource() },
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {},
                                    glass = true,
                                    glassProminent = true,
                                ) { Text("Play") }
                                Button(
                                    onClick = {},
                                    glass = true,
                                    glassFilled = true,
                                ) { Text("Options") }
                                Button(onClick = {}) { Text("Default") }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgress(Modifier.size(56.dp))
                                LoadingGlyph()
                            }
                        }
                    }
                }
            }
        }
    }
}
