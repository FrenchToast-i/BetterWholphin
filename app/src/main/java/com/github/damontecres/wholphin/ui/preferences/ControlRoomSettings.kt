package com.github.damontecres.wholphin.ui.preferences

import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.components.GlassSegmentedControl
import com.github.damontecres.wholphin.ui.theme.ExpressiveContrast
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.UiLook
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.getThemeColors
import com.github.damontecres.wholphin.ui.theme.labelRes
import com.github.damontecres.wholphin.ui.theme.wholphinFocusRim

/** The Control Room header: 64dp title row with a reserved clock slot on the right. */
@Composable
internal fun ExpressiveSettingsHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(112.dp))
    }
}

/** The 200dp section rail for the Control Room: one quiet pill per section. */
@Composable
internal fun ExpressiveSettingsRail(
    groups: List<PreferenceGroup<AppPreferences>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onRailFocus: () -> Unit = {},
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp, end = 20.dp),
        modifier = modifier.width(200.dp).fillMaxHeight(),
    ) {
        itemsIndexed(groups) { index, group ->
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()
            val active = index == selected
            val shape = ExpressiveTokens.largeShape
            Surface(
                onClick = { onSelect(index) },
                interactionSource = interactionSource,
                shape = ClickableSurfaceDefaults.shape(shape),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .onFocusChanged {
                            if (it.isFocused) {
                                onRailFocus()
                                onSelect(index)
                            }
                        }.expressiveScale(
                            interactionSource = interactionSource,
                            focusedScale = ExpressiveTokens.rowFocusScale,
                            pressedScale = ExpressiveTokens.pressScale,
                        ).wholphinFocusRim(focused, selected = active && false, shape = shape)
                        .then(if (active && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .phoneTouchClick { onSelect(index) },
                scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
                glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        focusedContainerColor =
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                        focusedContentColor =
                            if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                        pressedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        pressedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
            ) {
                Text(
                    text = stringResource(group.title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Section heading with the expressive shape marker. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveGroupHeader(
    title: String,
    index: Int,
    modifier: Modifier = Modifier,
) {
    val markerColor =
        when (index % 3) {
            0 -> MaterialTheme.colorScheme.primary
            1 -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.tertiary
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
    ) {
        ShapeMark(shape = MaterialShapes.Clover4Leaf, color = markerColor, modifier = Modifier.size(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** The Look selector row: three pills, a live preview strip and palette swatches. */
@Composable
internal fun LookSelectorPreference(
    currentLook: UiLook,
    selectedTheme: AppThemeColors,
    onSelectLook: (UiLook) -> Unit,
    onSelectTheme: (AppThemeColors) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = stringResource(R.string.look),
            style = if (glass) GlassType.settingsTitle else MaterialTheme.typography.titleMedium,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.look_summary),
            style = if (glass) GlassType.settingsSummary else MaterialTheme.typography.bodyMedium,
            color = if (glass) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (glass) {
            // iOS-style glass segmented control for the three looks. On a phone the segments
            // are touch targets too.
            GlassSegmentedControl(
                options = UiLook.entries,
                selected = currentLook,
                onSelect = onSelectLook,
                label = { look ->
                    stringResource(
                        when (look) {
                            UiLook.Classic -> R.string.look_classic
                            UiLook.Expressive -> R.string.look_expressive
                            UiLook.Glass -> R.string.look_glass
                        },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                UiLook.entries.forEach { look ->
                    val label =
                        stringResource(
                            when (look) {
                                UiLook.Classic -> R.string.look_classic
                                UiLook.Expressive -> R.string.look_expressive
                                UiLook.Glass -> R.string.look_glass
                            },
                        )
                    LookOptionPill(
                        label = label,
                        selected = currentLook == look,
                        onClick = { onSelectLook(look) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        LookPreviewStrip(currentLook = currentLook, selectedTheme = selectedTheme)
        Text(
            text = stringResource(R.string.app_theme),
            style = if (glass) GlassType.settingsTitle.copy(fontSize = 15.sp) else MaterialTheme.typography.titleSmall,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
        )
        PaletteSwatches(selectedTheme = selectedTheme, onSelectTheme = onSelectTheme)
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun LookOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = if (glass) GlassTokens.barShape else ExpressiveTokens.pillShape
    val container =
        if (glass) {
            when {
                selected && focused -> Color.White.copy(alpha = 0.92f)
                selected -> Color.White.copy(alpha = 0.22f)
                focused -> Color.White.copy(alpha = 0.16f)
                else -> Color.White.copy(alpha = 0.08f)
            }
        } else {
            when {
                selected && focused -> MaterialTheme.colorScheme.primary
                selected -> MaterialTheme.colorScheme.primaryContainer
                focused -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        }
    val content =
        if (glass) {
            if (selected && focused) Color.Black else Color.White.copy(alpha = if (selected) 1f else 0.82f)
        } else {
            when {
                selected && focused -> MaterialTheme.colorScheme.onPrimary
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                focused -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            }
        }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .phoneTouchClick(onClick = onClick)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.06f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).then(
                    when {
                        !glass -> Modifier.wholphinFocusRim(focused, selected = selected, shape = shape)
                        focused -> Modifier.border(1.5.dp, Color.White.copy(alpha = 0.75f), shape)
                        else -> Modifier
                    },
                ),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = container,
                focusedContentColor = content,
                pressedContainerColor = if (glass) Color.White.copy(alpha = 0.32f) else MaterialTheme.colorScheme.primary,
                pressedContentColor = if (glass) Color.White else MaterialTheme.colorScheme.onPrimary,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(5.dp)
                        .background(content, CircleShape),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = if (glass) GlassType.button else MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
        }
    }
}

/** Three miniature TV frames showing the current palette in each look. */
@Composable
private fun LookPreviewStrip(
    currentLook: UiLook,
    selectedTheme: AppThemeColors,
    modifier: Modifier = Modifier,
) {
    val colors = getThemeColors(selectedTheme).darkSchemeMaterial
    val glass = LocalLiquidGlass.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        UiLook.entries.forEach { look ->
            val active = look == currentLook
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                val frameShape = RoundedCornerShape(12.dp)
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .clip(frameShape)
                            .background(
                                when (look) {
                                    UiLook.Classic -> colors.surfaceContainerLow
                                    UiLook.Expressive -> colors.surfaceContainerHigh
                                    UiLook.Glass -> Color(0xFF101014)
                                },
                            ).then(
                                if (active) {
                                    Modifier.border(
                                        2.dp,
                                        if (glass) Color.White.copy(alpha = 0.9f) else colors.primary,
                                        frameShape,
                                    )
                                } else {
                                    Modifier.border(
                                        1.dp,
                                        if (glass) Color.White.copy(alpha = 0.24f) else colors.outlineVariant.copy(alpha = 0.5f),
                                        frameShape,
                                    )
                                },
                            ).padding(7.dp),
                ) {
                    when (look) {
                        UiLook.Classic -> {
                            // A quiet top bar and two plain cards.
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                repeat(4) {
                                    Box(
                                        Modifier
                                            .width(14.dp)
                                            .height(4.dp)
                                            .background(colors.onSurface.copy(alpha = if (it == 0) 0.7f else 0.25f), RoundedCornerShape(2.dp)),
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.align(Alignment.BottomStart),
                            ) {
                                repeat(3) {
                                    Box(
                                        Modifier
                                            .width(26.dp)
                                            .height(28.dp)
                                            .background(
                                                if (it == 0) colors.primaryContainer.copy(alpha = 0.8f) else colors.surfaceVariant,
                                                RoundedCornerShape(3.dp),
                                            ),
                                    )
                                }
                            }
                        }

                        UiLook.Expressive -> {
                            // A slim spine, a rounded stage and a tonal card.
                            Box(
                                Modifier
                                    .width(7.dp)
                                    .fillMaxHeight()
                                    .background(colors.primaryContainer.copy(alpha = 0.7f), RoundedCornerShape(50)),
                            )
                            Box(
                                Modifier
                                    .padding(start = 11.dp)
                                    .fillMaxWidth(0.68f)
                                    .height(24.dp)
                                    .background(colors.primary, RoundedCornerShape(8.dp)),
                            )
                            Box(
                                Modifier
                                    .padding(start = 11.dp, top = 28.dp)
                                    .fillMaxWidth(0.36f)
                                    .height(10.dp)
                                    .background(colors.tertiary, RoundedCornerShape(50)),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .width(22.dp)
                                    .height(30.dp)
                                    .background(colors.secondaryContainer, RoundedCornerShape(6.dp)),
                            )
                        }

                        UiLook.Glass -> {
                            // Floating capsules over a tinted field.
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(colors.primary.copy(alpha = 0.35f), colors.tertiary.copy(alpha = 0.25f)),
                                        ),
                                    ),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                repeat(3) {
                                    Box(
                                        Modifier
                                            .height(9.dp)
                                            .width(if (it == 0) 30.dp else 20.dp)
                                            .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(50)),
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.align(Alignment.BottomStart),
                            ) {
                                repeat(2) {
                                    Box(
                                        Modifier
                                            .width(28.dp)
                                            .height(20.dp)
                                            .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text =
                        stringResource(
                            when (look) {
                                UiLook.Classic -> R.string.look_classic
                                UiLook.Expressive -> R.string.look_expressive
                                UiLook.Glass -> R.string.look_glass
                            },
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (glass) {
                            if (active) Color.White else Color.White.copy(alpha = 0.62f)
                        } else if (active) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/** Palette medallions: each theme as a small expressive shape in its own colours. */
@Composable
private fun PaletteSwatches(
    selectedTheme: AppThemeColors,
    onSelectTheme: (AppThemeColors) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = stringArrayResource(R.array.app_theme_colors)
    val themes = remember { AppThemeColors.entries.filterNot { it == AppThemeColors.UNRECOGNIZED } }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        themes.forEachIndexed { index, theme ->
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()
            val selected = theme == selectedTheme
            val scheme = remember(theme) { getThemeColors(theme).darkSchemeMaterial }
            val glass = LocalLiquidGlass.current
            val shape = RoundedCornerShape(14.dp)
            val label = labels.getOrNull(index) ?: theme.name.lowercase()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    onClick = { onSelectTheme(theme) },
                    interactionSource = interactionSource,
                    shape = ClickableSurfaceDefaults.shape(shape),
                    modifier =
                        Modifier
                            .size(48.dp)
                            .phoneTouchClick { onSelectTheme(theme) }
                            .expressiveScale(
                                interactionSource = interactionSource,
                                focusedScale = 1.08f,
                                pressedScale = 0.96f,
                            ).then(
                                when {
                                    !glass -> Modifier.wholphinFocusRim(focused, selected = selected, shape = shape)
                                    focused -> Modifier.border(1.5.dp, Color.White.copy(alpha = 0.8f), shape)
                                    else -> Modifier
                                },
                            ),
                    scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
                    glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
                    colors =
                        ClickableSurfaceDefaults.colors(
                            containerColor =
                                if (glass) {
                                    if (selected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f)
                                } else if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            contentColor =
                                if (glass) {
                                    Color.White
                                } else if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            focusedContainerColor =
                                if (glass) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
                            focusedContentColor =
                                if (glass) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                            pressedContainerColor =
                                if (glass) Color.White.copy(alpha = 0.30f) else MaterialTheme.colorScheme.primaryContainer,
                            pressedContentColor =
                                if (glass) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                        PaletteMedallion(
                            primary = scheme.primary,
                            secondary = scheme.secondary,
                            tertiary = scheme.tertiary,
                            modifier = Modifier.size(30.dp),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = if (glass) Color.Black else Color.White,
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                        .size(14.dp)
                                        .background(
                                            if (glass) Color.White else MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        ).padding(1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color =
                        if (glass) {
                            if (selected) Color.White else Color.White.copy(alpha = 0.62f)
                        } else if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PaletteMedallion(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        ShapeMark(MaterialShapes.Cookie9Sided, primary, Modifier.fillMaxSize())
        ShapeMark(
            MaterialShapes.Circle,
            secondary.copy(alpha = 0.92f),
            Modifier.align(Alignment.TopEnd).size(14.dp),
        )
        ShapeMark(
            MaterialShapes.Clover4Leaf,
            tertiary,
            Modifier.align(Alignment.BottomStart).size(15.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ShapeMark(
    shape: androidx.graphics.shapes.RoundedPolygon,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val path = shape.toPath()
    Canvas(modifier) {
        val radius = size.minDimension / 2f
        withTransform({
            translate(size.width / 2f, size.height / 2f)
            scale(radius, radius, pivot = Offset.Zero)
        }) {
            drawPath(path = path, color = color)
        }
    }
}

/** Contrast as three inline pills. */
@Composable
internal fun ContrastPreference(
    current: ExpressiveContrast,
    onSelect: (ExpressiveContrast) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = stringResource(R.string.contrast_level),
            style = if (glass) GlassType.settingsTitle else MaterialTheme.typography.titleMedium,
            color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.contrast_summary),
            style = if (glass) GlassType.settingsSummary else MaterialTheme.typography.bodyMedium,
            color = if (glass) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ExpressiveContrast.entries.forEach { level ->
                ContrastPill(
                    label = stringResource(level.labelRes()),
                    selected = current == level,
                    onClick = { onSelect(level) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ContrastPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = if (glass) GlassTokens.barShape else ExpressiveTokens.pillShape
    val container =
        if (glass) {
            when {
                selected -> Color.White.copy(alpha = if (focused) 0.92f else 0.22f)
                focused -> Color.White.copy(alpha = 0.16f)
                else -> Color.White.copy(alpha = 0.08f)
            }
        } else {
            when {
                selected -> MaterialTheme.colorScheme.primary
                focused -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        }
    val content =
        if (glass) {
            when {
                selected && focused -> Color.Black
                focused -> Color.White
                else -> Color.White.copy(alpha = if (selected) 1f else 0.82f)
            }
        } else {
            when {
                selected -> MaterialTheme.colorScheme.onPrimary
                focused -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            }
        }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(shape),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .phoneTouchClick(onClick = onClick)
                .expressiveScale(
                    interactionSource = interactionSource,
                    focusedScale = 1.06f,
                    pressedScale = ExpressiveTokens.pressScale,
                ).then(
                    when {
                        !glass -> Modifier.wholphinFocusRim(focused, selected = selected, shape = shape)
                        focused -> Modifier.border(1.5.dp, Color.White.copy(alpha = 0.75f), shape)
                        else -> Modifier
                    },
                ),
        scale = ClickableSurfaceDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(Glow.None, Glow.None, Glow.None),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = container,
                contentColor = content,
                focusedContainerColor = container,
                focusedContentColor = content,
                pressedContainerColor =
                    if (glass) Color.White.copy(alpha = 0.30f) else MaterialTheme.colorScheme.primaryContainer,
                pressedContentColor =
                    if (glass) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
            ),
    ) {
        Text(
            text = label,
            style = if (glass) GlassType.button else MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}
