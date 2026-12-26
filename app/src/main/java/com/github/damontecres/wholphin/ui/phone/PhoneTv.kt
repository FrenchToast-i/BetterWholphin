package com.github.damontecres.wholphin.ui.phone

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.mobile.core.RemoteButton
import com.github.damontecres.wholphin.mobile.core.RemoteController
import com.github.damontecres.wholphin.services.PhoneTvViewModel
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import kotlinx.coroutines.launch

val LocalPhoneTv = staticCompositionLocalOf<PhoneTvViewModel?> { null }

/** Floating Remote button shown on phone pages; opens [PhoneRemoteDialog]. */
@Composable
fun PhoneRemoteLauncher(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    var showRemote by rememberSaveable { mutableStateOf(false) }
    Button(
        onClick = { showRemote = true },
        modifier = modifier,
        glassFilled = !compact,
        glass = compact,
        contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 16.dp, vertical = 0.dp),
        contentHeight = if (compact) 32.dp else 40.dp,
    ) {
        Text(
            text = "Remote",
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
    if (showRemote) {
        PhoneRemoteDialog(onDismiss = { showRemote = false })
    }
}

/** A small glass action that sends an item to the selected TV session. */
@Composable
fun PhonePlayOnTvAction(
    itemId: String?,
    positionMs: Long = 0L,
    modifier: Modifier = Modifier,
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
        glass = true,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        contentHeight = 40.dp,
    ) {
        Text(text = "Play on TV", style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Phone remote screen shown as a dialog over the real app shell. */
@Composable
fun PhoneRemoteDialog(
    onDismiss: () -> Unit,
) {
    val vm = LocalPhoneTv.current ?: return
    val state by vm.state.collectAsState()
    val device = state.selected
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BasicDialog(
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Remote", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = device?.displayName ?: "No TV connected",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                }
                Button(
                    onClick = { vm.refresh() },
                    glass = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    contentHeight = 36.dp,
                ) {
                    Text("Refresh", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (device == null) {
                Text(
                    text = "No Wholphin TV found on this network. Open the TV app on the same Wi-Fi, then refresh.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                if (state.devices.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        state.devices.forEach { tv ->
                            Button(
                                onClick = { vm.select(tv.id) },
                                glass = tv.id != device.id,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                contentHeight = 34.dp,
                            ) {
                                Text(text = tv.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                )
                if (device.hasNowPlaying) {
                    Text(
                        text =
                            "${RemoteController.formatTime(device.positionMs)} / " +
                                RemoteController.formatTime(device.durationMs) +
                                if (device.paused) "  (Paused)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    RemoteButtonCell("10s back", Modifier.weight(1f)) {
                        vm.sendRemote(RemoteButton.SEEK_BACKWARD)
                    }
                    RemoteButtonCell(
                        text = if (RemoteController.isPlaying(device)) "Pause" else "Play",
                        modifier = Modifier.weight(1.2f),
                        prominent = true,
                    ) {
                        vm.sendRemote(RemoteController.playPauseAction(device))
                    }
                    RemoteButtonCell("10s ahead", Modifier.weight(1f)) {
                        vm.sendRemote(RemoteButton.SEEK_FORWARD)
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    RemoteButtonCell("Previous", Modifier.weight(1f)) {
                        vm.sendRemote(RemoteButton.SKIP_PREVIOUS)
                    }
                    RemoteButtonCell("Next", Modifier.weight(1f)) {
                        vm.sendRemote(RemoteButton.SKIP_NEXT)
                    }
                    RemoteButtonCell("Stop", Modifier.weight(1f)) {
                        vm.stopTv()
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    RemoteButtonCell("Vol -", Modifier.weight(1f)) {
                        vm.sendRemote(RemoteButton.VOLUME_DOWN)
                    }
                    RemoteButtonCell(
                        text = if (device.muted) "Unmute" else "Mute",
                        modifier = Modifier.weight(1f),
                    ) {
                        vm.sendRemote(if (device.muted) RemoteButton.UNMUTE else RemoteButton.MUTE)
                    }
                    RemoteButtonCell("Vol +", Modifier.weight(1f)) {
                        vm.sendRemote(RemoteButton.VOLUME_UP)
                    }
                }
                Text(
                    text = "Use Search or Home to pick something else for the TV.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
            }
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onDismiss,
                glass = true,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                contentHeight = 38.dp,
            ) {
                Text("Close", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun RemoteButtonCell(
    text: String,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        glass = !prominent,
        glassProminent = prominent,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        contentHeight = 40.dp,
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
