package com.github.damontecres.wholphin.ui.setup

import com.github.damontecres.wholphin.ui.components.isPhoneLayout

import androidx.compose.foundation.clickable

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.tryRequestFocus

@Composable
fun PinEntry(
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by remember { mutableStateOf("") }
    val glass = LocalLiquidGlass.current
    // The glass colour scheme keeps a dark onSurface for text on light glass panes; inside the
    // smoked PIN dialog that ink disappears, so the dialog takes the same white ink and
    // section title as every other glass dialog.
    val ink = if (glass) Color.White else MaterialTheme.colorScheme.onSurface
    val buttonFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The dialog opens with no other focusable control; without this the D-pad does not
        // reach the PIN field and the remote feels dead until a direction press lands.
        buttonFocusRequester.tryRequestFocus()
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.then(if (isPhoneLayout()) Modifier.verticalScroll(rememberScrollState()) else Modifier),
    ) {
        Text(
            text = stringResource(R.string.enter_pin),
            style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.headlineLarge,
            color = ink,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (!isPhoneLayout()) {
            PinArrowRow(Modifier.align(Alignment.CenterHorizontally))
        }
        PinEntryDots(input.length, Modifier.align(Alignment.CenterHorizontally))
        if (isPhoneLayout()) {
            PinTouchKeypad(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                onKey = { ch ->
                    val str = if (ch == 'B') input.dropLast(1) else input + ch
                    if (str != input) {
                        onTextChange.invoke(str)
                        input = str
                    }
                },
            )
        }

        TextButton(
            onClick = onClickServerAuth,
            glassFilled = glass,
            modifier =
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .focusRequester(buttonFocusRequester)
                    .onKeyEvent {
                        if (it.type == KeyEventType.KeyUp) {
                            var str = input
                            str +=
                                when (it.key) {
                                    Key.DirectionUp -> "U"
                                    Key.DirectionRight -> "R"
                                    Key.DirectionDown -> "D"
                                    Key.DirectionLeft -> "L"
                                    Key.Zero, Key.NumPad0 -> "0"
                                    Key.One, Key.NumPad1 -> "1"
                                    Key.Two, Key.NumPad2 -> "2"
                                    Key.Three, Key.NumPad3 -> "3"
                                    Key.Four, Key.NumPad4 -> "4"
                                    Key.Five, Key.NumPad5 -> "5"
                                    Key.Six, Key.NumPad6 -> "6"
                                    Key.Seven, Key.NumPad7 -> "7"
                                    Key.Eight, Key.NumPad8 -> "8"
                                    Key.Nine, Key.NumPad9 -> "9"
                                    else -> return@onKeyEvent false
                                }
                            onTextChange.invoke(str)
                            input = str
                            return@onKeyEvent true
                        } else {
                            return@onKeyEvent false
                        }
                    },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.use_server_credentials),
                )
                Text(
                    text = stringResource(R.string.will_remove_pin),
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
fun PinEntryCreate(
    @StringRes title: Int,
    onTextChange: (String) -> Unit,
    onConfirm: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var input by remember { mutableStateOf("") }
    val glass = LocalLiquidGlass.current
    val ink = if (glass) Color.White else MaterialTheme.colorScheme.onSurface
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .then(if (isPhoneLayout()) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .onKeyEvent {
                    if (isEnterKey(it)) {
                        onConfirm?.invoke(input)
                        return@onKeyEvent true
                    }
                    if (it.type == KeyEventType.KeyUp) {
                        var str = input
                        str +=
                            when (it.key) {
                                Key.DirectionUp -> "U"
                                Key.DirectionRight -> "R"
                                Key.DirectionDown -> "D"
                                Key.DirectionLeft -> "L"
                                Key.Zero, Key.NumPad0 -> "0"
                                Key.One, Key.NumPad1 -> "1"
                                Key.Two, Key.NumPad2 -> "2"
                                Key.Three, Key.NumPad3 -> "3"
                                Key.Four, Key.NumPad4 -> "4"
                                Key.Five, Key.NumPad5 -> "5"
                                Key.Six, Key.NumPad6 -> "6"
                                Key.Seven, Key.NumPad7 -> "7"
                                Key.Eight, Key.NumPad8 -> "8"
                                Key.Nine, Key.NumPad9 -> "9"
                                else -> return@onKeyEvent false
                            }
                        onTextChange.invoke(str)
                        input = str
                        return@onKeyEvent true
                    } else {
                        return@onKeyEvent false
                    }
                }.focusable(),
    ) {
        Text(
            text = stringResource(title),
            style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.headlineLarge,
            color = ink,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (!isPhoneLayout()) {
            PinArrowRow(Modifier.align(Alignment.CenterHorizontally))
        }
        PinEntryDots(input.length, Modifier.align(Alignment.CenterHorizontally))
        if (isPhoneLayout()) {
            PinTouchKeypad(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                onKey = { ch ->
                    val str = if (ch == 'B') input.dropLast(1) else input + ch
                    if (str != input) {
                        onTextChange.invoke(str)
                        input = str
                    }
                },
                onConfirm = onConfirm?.let { { it(input) } },
            )
        }
        if (onConfirm != null && !isPhoneLayout()) {
            Text(
                text = stringResource(R.string.press_enter_to_confirm),
                style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.headlineSmall,
                color = ink,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
fun PinArrowRow(modifier: Modifier = Modifier) {
    val ink = if (LocalLiquidGlass.current) Color.White else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        val arrows =
            listOf(R.string.fa_arrow_left_long, R.string.fa_arrow_up_long, R.string.fa_arrow_right_long, R.string.fa_arrow_down_long)
        arrows.forEach {
            Text(
                text = stringResource(it),
                color = ink,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontAwesome,
            )
        }
        Text(
            text = stringResource(R.string.pin_digits_hint),
            color = ink,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun PinEntryDots(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val expressive = LocalMaterialExpressive.current
    val glass = LocalLiquidGlass.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(if (expressive) 4.dp else 2.dp),
        modifier =
            modifier
                .defaultMinSize(minWidth = 180.dp, minHeight = 40.dp)
                .then(
                    if (expressive) {
                        Modifier.animateContentSize(animationSpec = expressiveSpatialSpec())
                    } else {
                        Modifier
                    },
                ).then(
                    if (glass) {
                        Modifier.glassSurface(
                            shape = CircleShape,
                            tint = GlassTokens.sheetTint,
                            scrim = GlassTokens.SHEET_SCRIM,
                            elevation = GlassTokens.islandElevation,
                        )
                    } else {
                        Modifier.background(
                            if (expressive) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                            },
                            shape = CircleShape,
                        )
                    },
                ).padding(vertical = 16.dp),
    ) {
        repeat(count) {
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                expressive -> MaterialTheme.colorScheme.primary
                                glass -> Color.White
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 1f)
                            },
                        ).size(if (expressive) 10.dp else 8.dp),
            )
        }
    }
}

@Composable
private fun PinTouchKeypad(
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier,
    onConfirm: (() -> Unit)? = null,
) {
    val ink = if (LocalLiquidGlass.current) Color.White else MaterialTheme.colorScheme.onSurface
    val rows =
        listOf(
            listOf('1', '2', '3'),
            listOf('4', '5', '6'),
            listOf('7', '8', '9'),
            listOf('B', '0', if (onConfirm != null) 'E' else 'D'),
        )
    Column(
        modifier = modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { ch ->
                    Box(
                        modifier =
                            Modifier
                                .size(width = 68.dp, height = 44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    when (ch) {
                                        'B' -> onKey('B')
                                        'E' -> onConfirm?.invoke()
                                        else -> onKey(ch)
                                    }
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (ch == 'B') "DEL" else ch.toString(),
                            color = ink,
                        )
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf('U' to "Up", 'L' to "Left", 'R' to "Right", 'D' to "Down").forEach { (ch, label) ->
                Box(
                    modifier =
                        Modifier
                            .size(width = 50.dp, height = 44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { onKey(ch) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = label, color = ink, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun PinEntryDialog(
    onDismissRequest: () -> Unit,
    onTextChange: (String) -> Unit,
    onClickServerAuth: () -> Unit,
) {
    BasicDialog(
        onDismissRequest = onDismissRequest,
    ) {
        PinEntry(
            onTextChange = onTextChange,
            onClickServerAuth = onClickServerAuth,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@PreviewTvSpec
@Composable
private fun PinEntryPreview() {
    WholphinTheme {
        PinEntry(
            onTextChange = {},
            onClickServerAuth = {},
            modifier = Modifier,
        )
    }
}
