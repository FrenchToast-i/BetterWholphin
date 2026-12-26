package com.github.damontecres.wholphin.services

import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.BuildConfig
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.mobile.core.GeneralAction
import com.github.damontecres.wholphin.mobile.core.JellyfinUrls
import com.github.damontecres.wholphin.mobile.core.PlaystateAction
import com.github.damontecres.wholphin.mobile.core.RemoteButton
import com.github.damontecres.wholphin.mobile.core.RemoteCommand
import com.github.damontecres.wholphin.mobile.core.RemoteController
import com.github.damontecres.wholphin.mobile.core.SessionDiscovery
import com.github.damontecres.wholphin.mobile.core.SessionSnapshot
import com.github.damontecres.wholphin.mobile.core.TvDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.request.PlayRequest
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.SessionInfoDto
import timber.log.Timber
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

data class PhoneTvState(
    val devices: List<TvDevice> = emptyList(),
    val selectedId: String? = null,
    val polling: Boolean = false,
) {
    val selected: TvDevice?
        get() = devices.firstOrNull { it.id == selectedId } ?: devices.firstOrNull()
}

/**
 * Phone-to-TV discovery and control for the direct mobile port.
 *
 * Uses the real app's authenticated [ApiClient] and the shared rules in `mobile-core`
 * ([SessionDiscovery] and [RemoteController]) so the TV app itself does not change.
 */
@HiltViewModel
class PhoneTvViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val deviceInfo: DeviceInfo,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PhoneTvState())
        val state: StateFlow<PhoneTvState> = _state.asStateFlow()

        init {
            // Session discovery is a phone feature; the TV build must not poll sessions every 5s.
            if (BuildConfig.APPLICATION_ID.contains(".mobile")) {
                viewModelScope.launch {
                    while (isActive) {
                        refreshNow()
                        delay(5_000L)
                    }
                }
            }
        }

        fun refresh() {
            viewModelScope.launch { refreshNow(silent = false) }
        }

        fun select(sessionId: String) {
            _state.update { it.copy(selectedId = sessionId) }
        }

        private suspend fun refreshNow(silent: Boolean = true) {
            if (serverRepository.current.value == null) return
            try {
                val sessions = api.sessionApi.getSessions().content
                val snapshots = sessions.map { it.toSnapshot() }
                val devices = SessionDiscovery.discover(snapshots, ownDeviceId = deviceInfo.id)
                _state.update { current ->
                    val selected =
                        current.selectedId?.takeIf { id -> devices.any { it.id == id } }
                            ?: devices.firstOrNull()?.id
                    current.copy(devices = devices, selectedId = selected, polling = false)
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                if (!silent) {
                    Timber.v("Phone TV session poll failed: %s", ex.javaClass.simpleName)
                }
            }
        }

        private fun SessionInfoDto.toSnapshot(): SessionSnapshot {
            val play = playState
            val item = nowPlayingItem
            return SessionSnapshot(
                id = id,
                deviceId = deviceId,
                deviceName = deviceName,
                client = client,
                deviceType = deviceType,
                applicationVersion = applicationVersion,
                userName = userName,
                supportsMediaControl = supportsMediaControl,
                supportsRemoteControl = supportsRemoteControl,
                active = true,
                lastActivityEpochMs =
                    runCatching {
                        lastActivityDate?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                    }.getOrNull(),
                nowPlayingItemId = item?.id?.toString(),
                nowPlayingTitle = item?.name,
                nowPlayingType = item?.type?.name,
                nowPlayingDurationMs = item?.runTimeTicks?.let { JellyfinUrls.ticksToMs(it) },
                paused = play?.isPaused ?: false,
                positionMs = JellyfinUrls.ticksToMs(play?.positionTicks),
                volumeLevel = play?.volumeLevel,
                muted = play?.isMuted ?: false,
                canSeek = play?.canSeek ?: true,
            )
        }

        fun playOnTv(
            itemId: String,
            positionMs: Long = 0L,
            onResult: (String) -> Unit = {},
        ) {
            viewModelScope.launch {
                refreshNow()
                val device = _state.value.selected
                if (device == null) {
                    onResult("No Wholphin TV found on this network")
                    return@launch
                }
                try {
                    val uuid = UUID.fromString(itemId)
                    val cast = RemoteController.castCommand(uuid.toString(), positionMs)
                    api.sessionApi.play(
                        PlayRequest(
                            sessionId = device.id,
                            playCommand = PlayCommand.PLAY_NOW,
                            itemIds = listOf(uuid),
                            startPositionTicks = JellyfinUrls.msToTicks(cast.startPositionMs),
                        ),
                    )
                    onResult("Playing on ${device.displayName}")
                    delay(800L)
                    refreshNow()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Cast failed: %s", ex.javaClass.simpleName)
                    onResult("Could not play on TV: ${ex.javaClass.simpleName}")
                }
            }
        }

        fun sendRemote(
            button: RemoteButton,
            onResult: (String) -> Unit = {},
        ) {
            viewModelScope.launch {
                val device = _state.value.selected ?: return@launch
                val command = RemoteController.commandFor(button, device) ?: return@launch
                try {
                    when (command) {
                        is RemoteCommand.Playstate ->
                            api.sessionApi.sendPlaystateCommand(
                                device.id,
                                PlaystateCommand.valueOf(command.action.name),
                                command.seekPositionMs?.let { JellyfinUrls.msToTicks(it) },
                                serverRepository.currentUser?.id?.toString(),
                            )

                        is RemoteCommand.General ->
                            api.sessionApi.sendGeneralCommand(
                                device.id,
                                GeneralCommandType.valueOf(command.action.name),
                            )

                        is RemoteCommand.Cast -> Unit
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Remote command failed: %s", ex.javaClass.simpleName)
                    onResult("Remote command failed")
                }
                delay(400L)
                refreshNow()
            }
        }

        fun seekTv(positionMs: Long) {
            viewModelScope.launch {
                val device = _state.value.selected ?: return@launch
                val target = RemoteController.absoluteSeekTarget(positionMs, device.durationMs)
                try {
                    api.sessionApi.sendPlaystateCommand(
                        device.id,
                        PlaystateCommand.SEEK,
                        JellyfinUrls.msToTicks(target),
                        serverRepository.currentUser?.id?.toString(),
                    )
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Remote seek failed: %s", ex.javaClass.simpleName)
                }
                delay(400L)
                refreshNow()
            }
        }

        fun stopTv() {
            viewModelScope.launch {
                val device = _state.value.selected ?: return@launch
                try {
                    api.sessionApi.sendPlaystateCommand(
                        device.id,
                        PlaystateCommand.STOP,
                        null,
                        serverRepository.currentUser?.id?.toString(),
                    )
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Remote stop failed: %s", ex.javaClass.simpleName)
                }
                delay(400L)
                refreshNow()
            }
        }
    }
