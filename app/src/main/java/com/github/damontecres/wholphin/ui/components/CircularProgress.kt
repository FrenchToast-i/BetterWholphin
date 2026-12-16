package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * A loading indicator.
 *
 * With Material 3 Expressive on, the wavy shape-morphing indicator is the official expressive
 * loading mark, so every loader that goes through this file gets it. Classic and glass keep the
 * original progress spinner.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CircularProgress(modifier: Modifier = Modifier) {
    if (LocalMaterialExpressive.current) {
        BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 56.dp).coerceAtLeast(16.dp)
            LoadingIndicator(
                modifier = Modifier.size(side),
                color = MaterialTheme.colorScheme.border,
            )
        }
    } else {
        Box(modifier = modifier) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.border,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .align(Alignment.Center),
            )
        }
    }
}

/** A contained expressive loader: the indicator sits in its tonal pill. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingGlyph(
    modifier: Modifier = Modifier,
    width: Dp = 84.dp,
    height: Dp = 64.dp,
) {
    if (LocalMaterialExpressive.current) {
        ContainedLoadingIndicator(
            modifier = modifier.size(width = width, height = height),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            indicatorColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    } else {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.border,
            modifier = modifier.size(48.dp),
        )
    }
}

/**
 * Fill the space with a loading indicator and take focus
 */
@Composable
fun LoadingPage(
    modifier: Modifier = Modifier,
    focusEnabled: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    if (focusEnabled) {
        LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable(focusEnabled),
    ) {
        LoadingGlyph(Modifier.align(Alignment.Center))
    }
}

/**
 * Fill the space and take focus, showing a loading indicator after the specified delay
 */
@Composable
fun DelayedLoadingPage(
    modifier: Modifier = Modifier,
    focusEnabled: Boolean = true,
    delay: Duration = 300.milliseconds,
) {
    val focusRequester = remember { FocusRequester() }
    if (focusEnabled) {
        LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delay)
        show = true
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable(focusEnabled),
    ) {
        if (show) {
            LoadingGlyph(Modifier.align(Alignment.Center))
        }
    }
}
