package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.glassPlayerDeck
import com.github.damontecres.wholphin.ui.theme.LocalReduceMotion
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Shows a rotating indicator when seeking. Displays the amount of seconds in the [durationMs].
 */
@Composable
fun SkipIndicator(
    durationMs: Long,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backward = durationMs < 0
    var currentRotation by remember { mutableFloatStateOf(0f) }
    val rotation = remember { Animatable(currentRotation) }
    val expressive = LocalMaterialExpressive.current
    val reduced = LocalReduceMotion.current
    val rotationSpec =
        if (expressive) {
            expressiveSpatialSpec<Float>()
        } else {
            tween(
                durationMillis = 800,
            )
        }
    LaunchedEffect(durationMs, backward, onFinish, rotationSpec) {
        if (reduced) {
            // Under reduced motion the arrow stays put and the count still shows for a moment.
            delay(500)
        } else {
            rotation.animateTo(
                targetValue = currentRotation + if (backward) -270f else 270f,
                animationSpec = rotationSpec,
            ) {
                currentRotation = value
            }
        }
        onFinish()
    }

    // A smoked disc keeps the arrow and count readable over bright frames; bare white ink on
    // white snow (or a bright wall) disappeared completely.
    val glass = LocalLiquidGlass.current
    Box(
        modifier =
            modifier
                .size(55.dp, 55.dp)
                .then(
                    if (glass) {
                        Modifier.glassPlayerDeck(shape = CircleShape)
                    } else {
                        Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    },
                ),
    ) {
        Image(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .rotate(currentRotation)
                    .ifElse(backward, Modifier.scale(scaleX = -1f, scaleY = 1f)),
            painter = painterResource(id = R.drawable.circular_arrow_right),
            contentDescription = null,
        )
        Text(
            modifier = Modifier.align(Alignment.Center),
            color = Color.White,
            fontSize = 13.sp,
            style = MaterialTheme.typography.bodySmall,
            text = abs(durationMs / 1000).toString(),
        )
    }
}
