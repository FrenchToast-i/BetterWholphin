package com.github.damontecres.wholphin.ui.phone

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.FontAwesome
import androidx.compose.ui.res.stringResource
import com.github.damontecres.wholphin.R
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.mobile.core.RemoteButton
import com.github.damontecres.wholphin.mobile.core.RemoteController
import com.github.damontecres.wholphin.services.PhoneTvViewModel
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.glassCapsule
import kotlinx.coroutines.launch

val LocalPhoneTv = staticCompositionLocalOf<PhoneTvViewModel?> { null }

/** Top bar Remote control on phones: a 50dp glass disc with a TV glyph. */
@Composable
fun PhoneRemoteTopBarIcon(
    modifier: Modifier = Modifier,
) {
    var showRemote by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier =
            modifier
                .size(50.dp)
                .semantics { contentDescription = "Remote" }
                .glassCapsule(shape = GlassTokens.barShape)
                .phoneTouchClick(onClick = { showRemote = true }),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.fa_tv),
            fontFamily = FontAwesome,
            fontSize = 21.sp,
            color = Color.White.copy(alpha = 0.94f),
        )
    }
    if (showRemote) {
        PhoneRemoteDialog(onDismiss = { showRemote = false })
    }
}

/** Remote action used in the player header. */
@Composable
fun PhoneRemoteLauncher(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    var showRemote by rememberSaveable { mutableStateOf(false) }
    Button(
        onClick = { showRemote = true },
        modifier = modifier,
        glassFilled = true,
        contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 16.dp, vertical = 0.dp),
        contentHeight = if (compact) 36.dp else 48.dp,
    ) {
        Text(
            text = "Remote",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            maxLines = 1,
        )
    }
    if (showRemote) {
        PhoneRemoteDialog(onDismiss = { showRemote = false })
    }
}

/** A filled glass action that sends an item to the selected TV session. */
@Composable
fun PhonePlayOnTvAction(
    itemId: String?,
    positionMs: Long = 0L,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val vm = LocalPhoneTv.current ?: return
    if (!isPhoneLayout() || itemId == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Button(
        onClick = {
            scope.launch {
                vm.playOnTv(itemId, positionMs) { message ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        },
        modifier = modifier,
        glassFilled = true,
        contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 12.dp, vertical = 0.dp),
        contentHeight = if (compact) 36.dp else 48.dp,
    ) {
        Text(
            text = "Play on TV",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 13.sp else 14.sp),
            maxLines = 1,
        )
    }
}

/** Phone remote screen shown as a dark dialog over the real app shell. */
@Composable
fun PhoneRemoteDialog(
    onDismiss: () -> Unit,
) {
    val vm = LocalPhoneTv.current ?: return
    val state by vm.state.collectAsState()
    val device = state.selected
    BasicDialog(
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Remote",
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp),
                        )
                        Text(
                            text = device?.displayName ?: "No TV connected",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        )
                    }
                    RemoteButtonCell(
                        text = "Refresh",
                        onClick = { vm.refresh() },
                    )
                }
                if (device == null) {
                    Text(
                        text = "No Wholphin TV found on this network. Open the TV app on the same Wi-Fi, then refresh.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    )
                } else {
                    if (state.devices.size > 1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            state.devices.forEach { tv ->
                                Box(Modifier.weight(1f)) {
                                    RemoteButtonCell(
                                        text = tv.displayName,
                                        onClick = { vm.select(tv.id) },
                                        prominent = tv.id == device.id,
                                        fontSize = 13,
                                        fillWidth = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text =
                            if (device.hasNowPlaying) {
                                "Now playing: ${device.nowPlayingTitle.orEmpty()}"
                            } else {
                                "Nothing is playing on the TV."
                            },
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                        maxLines = 2,
                    )
                    if (device.hasNowPlaying) {
                        Text(
                            text =
                                "${RemoteController.formatTime(device.positionMs)} / " +
                                    RemoteController.formatTime(device.durationMs) +
                                    if (device.paused) "  (Paused)" else "",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        )
                    }
                    // Three columns of 48dp filled capsules, 16dp apart, in two rows.
                    RemoteGridRow(
                        listOf(
                            "Previous" to { vm.sendRemote(RemoteButton.SKIP_PREVIOUS) },
                            (if (RemoteController.isPlaying(device)) "Pause" else "Play") to {
                                vm.sendRemote(RemoteController.playPauseAction(device))
                            },
                            "Next" to { vm.sendRemote(RemoteButton.SKIP_NEXT) },
                        ),
                        prominentIndex = 1,
                    )
                    RemoteGridRow(
                        listOf(
                            "Vol -" to { vm.sendRemote(RemoteButton.VOLUME_DOWN) },
                            (if (device.muted) "Unmute" else "Mute") to {
                                vm.sendRemote(if (device.muted) RemoteButton.UNMUTE else RemoteButton.MUTE)
                            },
                            "Vol +" to { vm.sendRemote(RemoteButton.VOLUME_UP) },
                        ),
                    )
                    Text(
                        text = "Use Search or Home to pick something else for the TV.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    )
                }
                RemoteButtonCell(
                    text = "Close",
                    onClick = onDismiss,
                    fontSize = 15,
                    fillWidth = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun RemoteGridRow(
    cells: List<Pair<String, () -> Unit>>,
    prominentIndex: Int = -1,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        cells.forEachIndexed { index, (label, action) ->
            Box(Modifier.weight(1f)) {
                RemoteButtonCell(
                    text = label,
                    modifier = Modifier.fillMaxWidth(),
                    prominent = index == prominentIndex,
                    fillWidth = true,
                    onClick = action,
                )
            }
        }
    }
}

@Composable
fun RemoteButtonCell(
    text: String,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    fontSize: Int = 15,
    fillWidth: Boolean = false,
    onClick: () -> Unit,
) {
    // The dialog scrim is nearly black, so the usual smoked glass fill would vanish into it.
    // Draw a light translucent capsule under the glass interaction layer instead.
    val label: @Composable () -> Unit = {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = fontSize.sp),
            color = if (prominent) Color.Black else Color.White,
            maxLines = 1,
        )
    }
    Button(
        onClick = onClick,
        modifier =
            modifier
                .background(
                    color = if (prominent) Color.White.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.20f),
                    shape = GlassTokens.barShape,
                ),
        glass = !prominent,
        glassProminent = prominent,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        contentHeight = 48.dp,
    ) {
        if (fillWidth) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                label()
            }
        } else {
            label()
        }
    }
}
