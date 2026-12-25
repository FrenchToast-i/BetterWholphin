package com.github.damontecres.wholphin.mobile

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.github.damontecres.wholphin.mobile.core.GeneralAction
import com.github.damontecres.wholphin.mobile.core.JellyfinUrls
import com.github.damontecres.wholphin.mobile.core.PlayerMode
import com.github.damontecres.wholphin.mobile.core.PlaystateAction
import com.github.damontecres.wholphin.mobile.core.RemoteButton
import com.github.damontecres.wholphin.mobile.core.RemoteCommand
import com.github.damontecres.wholphin.mobile.core.RemoteController
import com.github.damontecres.wholphin.mobile.core.SessionDiscovery
import com.github.damontecres.wholphin.mobile.core.SessionSnapshot
import com.github.damontecres.wholphin.mobile.core.TvDevice
import com.github.damontecres.wholphin.util.IoApiClientFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.quickConnectApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.AuthenticateUserByName
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.QuickConnectDto
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.jellyfin.sdk.model.api.request.PlayRequest
import timber.log.Timber
import java.time.ZoneId
import java.util.UUID

data class QuickConnectUi(
    val code: String,
    val secret: String,
)

data class MobileState(
    val bootstrapped: Boolean = false,
    val signedIn: Boolean = false,
    val serverUrl: String = "",
    val userName: String = "",
    val userId: String? = null,
    val signingIn: Boolean = false,
    val error: String? = null,
    val quickConnect: QuickConnectUi? = null,
    val tvDevices: List<TvDevice> = emptyList(),
    val selectedTvSessionId: String? = null,
    val mode: PlayerMode = PlayerMode.PHONE,
    val message: String? = null,
) {
    val selectedTv: TvDevice?
        get() =
            tvDevices.firstOrNull { it.id == selectedTvSessionId }
                ?: tvDevices.firstOrNull()

    val hasTv: Boolean get() = tvDevices.isNotEmpty()
}

/** Phone playback source resolved from Jellyfin before ExoPlayer starts. */
data class PhonePlayback(
    val item: BaseItemDto,
    val url: String,
    val mediaSourceId: String?,
    val playSessionId: String?,
    val playMethod: PlayMethod,
    val startPositionMs: Long,
)

class MobileContainer(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("mobile_session", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val dbDeviceId: String =
        prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }

    private val deviceName: String = "${Build.MANUFACTURER.orEmpty().ifBlank { "Android" }} ${Build.MODEL}".trim()

    private val okHttpClient: OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(45, java.util.concurrent.TimeUnit.SECONDS)
            .build()

    private val okHttpFactory = OkHttpFactory(okHttpClient)

    private val jellyfin: Jellyfin =
        createJellyfin {
            this.context = appContext
            clientInfo =
                ClientInfo(
                    name = SessionDiscovery.MOBILE_CLIENT_NAME,
                    version = BuildConfig.VERSION_NAME,
                )
            deviceInfo = DeviceInfo(id = dbDeviceId, name = deviceName)
            // Run every Jellyfin API request on Dispatchers.IO. The SDK reads the response
            // body on the caller's dispatcher, which fails on the main thread.
            apiClientFactory = IoApiClientFactory(okHttpFactory)
            socketConnectionFactory = okHttpFactory
            minimumServerVersion = Jellyfin.minimumVersion
        }

    val api: ApiClient = jellyfin.createApi()

    private var sessionPollJob: Job? = null
    private var quickConnectJob: Job? = null

    private val _state = MutableStateFlow(MobileState())
    val state: StateFlow<MobileState> = _state

    init {
        restoreSession()
    }

    private fun uid(): UUID =
        _state.value.userId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: error("Not signed in")

    fun clearMessage() {
        _state.update { it.copy(message = null, error = null) }
    }

    fun setMessage(message: String?) {
        _state.update { it.copy(message = message) }
    }

    // region Sign-in / session

    private fun restoreSession() {
        val url = prefs.getString(KEY_SERVER_URL, null)
        val token = prefs.getString(KEY_TOKEN, null)
        val userId = prefs.getString(KEY_USER_ID, null)
        val userName = prefs.getString(KEY_USER_NAME, null)
        if (!url.isNullOrBlank() && !token.isNullOrBlank() && !userId.isNullOrBlank()) {
            api.update(baseUrl = url, accessToken = token)
            _state.update {
                it.copy(
                    bootstrapped = true,
                    signedIn = true,
                    serverUrl = url,
                    userId = userId,
                    userName = userName.orEmpty(),
                )
            }
            startPolling()
            scope.launch {
                try {
                    val me = api.userApi.getCurrentUser().content
                    val name = me.name.orEmpty()
                    _state.update {
                        it.copy(userId = me.id.toString(), userName = name, signedIn = true)
                    }
                    prefs.edit().putString(KEY_USER_NAME, name).apply()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: InvalidStatusException) {
                    if (ex.status == 401 || ex.status == 403) {
                        signOut()
                    }
                } catch (ex: Exception) {
                    // Offline: keep the saved session. Screens report their own network errors.
                    Timber.w("Could not refresh current user: %s", ex.javaClass.simpleName)
                }
            }
        } else {
            _state.update { it.copy(bootstrapped = true) }
        }
    }

    fun signIn(
        serverUrlInput: String,
        username: String,
        password: String,
    ) {
        val url = JellyfinUrls.normalizeServerUrl(serverUrlInput)
        if (url.isBlank() || username.isBlank()) {
            _state.update { it.copy(error = "Enter a server, user name and password") }
            return
        }
        quickConnectJob?.cancel()
        _state.update { it.copy(signingIn = true, error = null, quickConnect = null) }
        scope.launch {
            try {
                api.update(baseUrl = url, accessToken = null)
                val result =
                    api.userApi
                        .authenticateUserByName(AuthenticateUserByName(username.trim(), password))
                        .content
                finishSignIn(url, result)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("Sign in failed: %s", ex.javaClass.simpleName)
                _state.update {
                    it.copy(
                        signingIn = false,
                        error = if (ex is InvalidStatusException && ex.status == 401) {
                            "Wrong user name or password"
                        } else {
                            "Could not sign in: ${ex.javaClass.simpleName}"
                        },
                    )
                }
            }
        }
    }

    fun startQuickConnect(serverUrlInput: String) {
        val url = JellyfinUrls.normalizeServerUrl(serverUrlInput)
        if (url.isBlank()) {
            _state.update { it.copy(error = "Enter a server address first") }
            return
        }
        quickConnectJob?.cancel()
        _state.update { it.copy(signingIn = false, error = null, quickConnect = null) }
        quickConnectJob =
            scope.launch {
                try {
                    api.update(baseUrl = url, accessToken = null)
                    var result = api.quickConnectApi.initiateQuickConnect().content
                    _state.update {
                        it.copy(quickConnect = QuickConnectUi(result.code, result.secret))
                    }
                    var attempts = 0
                    while (!result.authenticated && isActive && attempts < 120) {
                        delay(3_000L)
                        attempts++
                        result = api.quickConnectApi.getQuickConnectState(secret = result.secret).content
                    }
                    if (!result.authenticated) {
                        _state.update { it.copy(quickConnect = null, error = "Quick Connect code expired") }
                        return@launch
                    }
                    val auth =
                        api.userApi
                            .authenticateWithQuickConnect(QuickConnectDto(secret = result.secret))
                            .content
                    finishSignIn(url, auth)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Quick Connect failed: %s", ex.javaClass.simpleName)
                    _state.update {
                        it.copy(
                            quickConnect = null,
                            error = if (ex is InvalidStatusException && ex.status == 401) {
                                "Quick Connect is disabled on this server"
                            } else {
                                "Quick Connect failed: ${ex.javaClass.simpleName}"
                            },
                        )
                    }
                }
            }
    }

    fun cancelQuickConnect() {
        quickConnectJob?.cancel()
        quickConnectJob = null
        _state.update { it.copy(quickConnect = null, signingIn = false) }
    }

    private suspend fun finishSignIn(
        url: String,
        result: org.jellyfin.sdk.model.api.AuthenticationResult,
    ) {
        val token = result.accessToken ?: error("No access token returned")
        val user = result.user ?: error("No user returned")
        prefs
            .edit()
            .putString(KEY_SERVER_URL, url)
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER_ID, user.id.toString())
            .putString(KEY_USER_NAME, user.name.orEmpty())
            .apply()
        api.update(baseUrl = url, accessToken = token)
        _state.update {
            it.copy(
                signingIn = false,
                signedIn = true,
                serverUrl = url,
                userName = user.name.orEmpty(),
                userId = user.id.toString(),
                error = null,
                quickConnect = null,
                bootstrapped = true,
            )
        }
        startPolling()
    }

    fun signOut() {
        sessionPollJob?.cancel()
        quickConnectJob?.cancel()
        prefs
            .edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_USER_NAME)
            .apply()
        api.update(baseUrl = null, accessToken = null)
        _state.update {
            MobileState(bootstrapped = true, serverUrl = it.serverUrl)
        }
    }

    // endregion

    // region Sessions / TV remote

    private fun startPolling() {
        sessionPollJob?.cancel()
        sessionPollJob =
            scope.launch {
                while (isActive) {
                    refreshSessionsOnce()
                    delay(4_000L)
                }
            }
    }

    suspend fun refreshSessionsOnce() {
        if (!_state.value.signedIn) return
        try {
            val sessions = api.sessionApi.getSessions().content
            val snapshots = sessions.map { it.toSnapshot() }
            val devices = SessionDiscovery.discover(snapshots, ownDeviceId = dbDeviceId)
            _state.update { current ->
                val selected =
                    current.selectedTvSessionId?.takeIf { id -> devices.any { it.id == id } }
                        ?: devices.firstOrNull()?.id
                val mode =
                    if (current.mode == PlayerMode.TV && devices.isEmpty()) {
                        PlayerMode.PHONE
                    } else {
                        current.mode
                    }
                current.copy(
                    tvDevices = devices,
                    selectedTvSessionId = selected,
                    mode = mode,
                )
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.v("Session poll failed: %s", ex.javaClass.simpleName)
        }
    }

    private fun org.jellyfin.sdk.model.api.SessionInfoDto.toSnapshot(): SessionSnapshot {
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

    fun setMode(mode: PlayerMode) {
        if (mode == PlayerMode.TV && !_state.value.hasTv) {
            _state.update { it.copy(message = "No Wholphin TV found on this network") }
            return
        }
        _state.update { it.copy(mode = mode) }
    }

    fun selectTv(sessionId: String) {
        _state.update { it.copy(selectedTvSessionId = sessionId) }
    }

    suspend fun playOnTv(
        itemId: UUID,
        positionMs: Long = 0L,
    ): Boolean {
        val device = _state.value.selectedTv
        if (device == null) {
            _state.update { it.copy(message = "No Wholphin TV found on this network") }
            return false
        }
        return try {
            val cast = RemoteController.castCommand(itemId.toString(), positionMs)
            api.sessionApi.play(
                PlayRequest(
                    sessionId = device.id,
                    playCommand = PlayCommand.PLAY_NOW,
                    itemIds = listOf(itemId),
                    startPositionTicks = JellyfinUrls.msToTicks(cast.startPositionMs),
                ),
            )
            _state.update {
                it.copy(
                    mode = PlayerMode.TV,
                    selectedTvSessionId = device.id,
                    message = "Playing on ${device.displayName}",
                )
            }
            scope.launch {
                delay(1_000L)
                refreshSessionsOnce()
            }
            true
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w("Cast failed: %s", ex.javaClass.simpleName)
            _state.update { it.copy(message = "Could not play on TV: ${ex.javaClass.simpleName}") }
            false
        }
    }

    suspend fun sendRemote(button: RemoteButton) {
        val device = _state.value.selectedTv ?: return
        val command = RemoteController.commandFor(button, device) ?: return
        try {
            when (command) {
                is RemoteCommand.Playstate -> {
                    api.sessionApi.sendPlaystateCommand(
                        device.id,
                        PlaystateCommand.valueOf(command.action.name),
                        command.seekPositionMs?.let { JellyfinUrls.msToTicks(it) },
                        _state.value.userId,
                    )
                }

                is RemoteCommand.General -> {
                    api.sessionApi.sendGeneralCommand(
                        device.id,
                        GeneralCommandType.valueOf(command.action.name),
                    )
                }

                is RemoteCommand.Cast -> {
                    // Handled by playOnTv.
                }
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w("Remote command failed: %s", ex.javaClass.simpleName)
            _state.update { it.copy(message = "Remote command failed") }
        }
        delay(400L)
        refreshSessionsOnce()
    }

    suspend fun seekTv(positionMs: Long) {
        val device = _state.value.selectedTv ?: return
        val target = RemoteController.absoluteSeekTarget(positionMs, device.durationMs)
        try {
            api.sessionApi.sendPlaystateCommand(
                device.id,
                PlaystateCommand.SEEK,
                JellyfinUrls.msToTicks(target),
                _state.value.userId,
            )
            delay(400L)
            refreshSessionsOnce()
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w("TV seek failed: %s", ex.javaClass.simpleName)
        }
    }

    suspend fun stopTv() {
        val device = _state.value.selectedTv ?: return
        try {
            api.sessionApi.sendPlaystateCommand(
                device.id,
                PlaystateCommand.STOP,
                null,
                _state.value.userId,
            )
            delay(400L)
            refreshSessionsOnce()
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w("TV stop failed: %s", ex.javaClass.simpleName)
        }
    }

    // endregion

    // region Library browsing

    suspend fun fetchLibraries(): List<BaseItemDto> =
        api.userViewsApi.getUserViews(userId = uid()).content.items

    suspend fun fetchResume(): List<BaseItemDto> =
        api.itemsApi
            .getResumeItems(
                GetResumeItemsRequest(
                    userId = uid(),
                    fields = ITEM_FIELDS,
                    limit = 20,
                    mediaTypes = listOf(MediaType.VIDEO),
                    enableTotalRecordCount = false,
                ),
            ).content.items

    suspend fun fetchNextUp(): List<BaseItemDto> =
        api.tvShowsApi
            .getNextUp(
                GetNextUpRequest(
                    userId = uid(),
                    fields = ITEM_FIELDS,
                    imageTypeLimit = 1,
                    limit = 20,
                    enableUserData = true,
                    enableResumable = false,
                    enableRewatching = false,
                    enableTotalRecordCount = false,
                ),
            ).content.items

    suspend fun fetchItems(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>? = null,
        sortBy: List<ItemSortBy> = listOf(ItemSortBy.SORT_NAME),
        sortOrder: List<SortOrder> = listOf(SortOrder.ASCENDING),
        searchTerm: String? = null,
        limit: Int = 100,
        recursive: Boolean = true,
    ): List<BaseItemDto> =
        api.itemsApi
            .getItems(
                userId = uid(),
                parentId = parentId,
                recursive = recursive,
                includeItemTypes = includeTypes,
                sortBy = sortBy,
                sortOrder = sortOrder,
                searchTerm = searchTerm?.takeIf { it.isNotBlank() },
                fields = ITEM_FIELDS,
                enableUserData = true,
                limit = limit,
            ).content.items

    suspend fun fetchItem(itemId: UUID): BaseItemDto =
        api.userLibraryApi.getItem(itemId).content

    suspend fun fetchEpisodes(seriesId: UUID): List<BaseItemDto> =
        fetchItems(
            parentId = seriesId,
            includeTypes = listOf(BaseItemKind.EPISODE),
            sortBy = listOf(ItemSortBy.PARENT_INDEX_NUMBER, ItemSortBy.INDEX_NUMBER),
            sortOrder = listOf(SortOrder.ASCENDING),
            limit = 200,
        )

    fun imageUrl(
        item: BaseItemDto?,
        imageType: ImageType = ImageType.PRIMARY,
        maxWidth: Int = 600,
    ): String? {
        if (item == null) return null
        val base = _state.value.serverUrl
        val token = prefs.getString(KEY_TOKEN, null)
        val tag =
            when (imageType) {
                ImageType.BACKDROP -> item.backdropImageTags?.firstOrNull()
                else -> item.imageTags?.get(imageType)
            }
        val typeName =
            when (imageType) {
                ImageType.BACKDROP -> "Backdrop"
                ImageType.THUMB -> "Thumb"
                ImageType.LOGO -> "Logo"
                else -> "Primary"
            }
        if (tag == null && imageType != ImageType.PRIMARY) {
            // Fall back to the primary image when a backdrop/thumb is not scraped.
            val primaryTag = item.imageTags?.get(ImageType.PRIMARY)
            if (primaryTag == null && item.backdropImageTags.isNullOrEmpty()) return null
            if (primaryTag != null) {
                return JellyfinUrls.imageUrl(
                    base,
                    item.id.toString(),
                    "Primary",
                    primaryTag,
                    maxWidth,
                    token,
                )
            }
        }
        return JellyfinUrls.imageUrl(
            base,
            item.id.toString(),
            typeName,
            tag ?: item.imageTags?.get(ImageType.PRIMARY),
            maxWidth,
            token,
        )
    }

    fun itemTitle(item: BaseItemDto): String =
        buildString {
            append(item.name.orEmpty().ifBlank { "Untitled" })
            if (item.type == BaseItemKind.EPISODE && item.indexNumber != null) {
                val season = item.parentIndexNumber
                append(" · ")
                if (season != null) append("S").append(season)
                append("E").append(item.indexNumber)
            }
        }

    // endregion

    // region Phone playback

    suspend fun preparePhonePlayback(
        itemId: UUID,
        positionMs: Long,
    ): PhonePlayback {
        val item = api.userLibraryApi.getItem(itemId).content
        val response =
            try {
                api.mediaInfoApi
                    .getPostedPlaybackInfo(
                        itemId,
                        PlaybackInfoDto(
                            userId = uid(),
                            startTimeTicks = JellyfinUrls.msToTicks(positionMs),
                            maxStreamingBitrate = 120_000_000,
                            enableDirectPlay = true,
                            enableDirectStream = true,
                            allowVideoStreamCopy = true,
                            allowAudioStreamCopy = true,
                            enableTranscoding = true,
                            autoOpenLiveStream = true,
                        ),
                    ).content
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w("PlaybackInfo failed, using direct stream: %s", ex.javaClass.simpleName)
                null
            }
        val source = response?.mediaSources?.firstOrNull()
        val base = _state.value.serverUrl
        val token = prefs.getString(KEY_TOKEN, "").orEmpty()
        val transcodingUrl = source?.transcodingUrl
        val url =
            if (!transcodingUrl.isNullOrBlank()) {
                JellyfinUrls.appendApiKey(JellyfinUrls.absoluteUrl(base, transcodingUrl), token)
            } else {
                JellyfinUrls.directStreamUrl(
                    base,
                    itemId.toString(),
                    source?.id,
                    token,
                )
            }
        val method =
            when {
                !transcodingUrl.isNullOrBlank() -> PlayMethod.TRANSCODE
                source?.supportsDirectPlay == true || source == null -> PlayMethod.DIRECT_PLAY
                else -> PlayMethod.DIRECT_STREAM
            }
        return PhonePlayback(
            item = item,
            url = url,
            mediaSourceId = source?.id,
            playSessionId = response?.playSessionId?.takeIf { it.isNotBlank() },
            playMethod = method,
            startPositionMs = positionMs.coerceAtLeast(0L),
        )
    }

    suspend fun reportPlaybackStart(
        playback: PhonePlayback,
        paused: Boolean,
    ) {
        try {
            api.playStateApi.reportPlaybackStart(
                PlaybackStartInfo(
                    canSeek = true,
                    itemId = playback.item.id,
                    isPaused = paused,
                    playMethod = playback.playMethod,
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                    isMuted = false,
                    positionTicks = JellyfinUrls.msToTicks(playback.startPositionMs),
                    mediaSourceId = playback.mediaSourceId,
                    playSessionId = playback.playSessionId,
                ),
            )
        } catch (ex: Exception) {
            Timber.w("reportPlaybackStart failed: %s", ex.javaClass.simpleName)
        }
    }

    suspend fun reportPlaybackProgress(
        playback: PhonePlayback,
        positionMs: Long,
        paused: Boolean,
    ) {
        try {
            api.playStateApi.reportPlaybackProgress(
                PlaybackProgressInfo(
                    canSeek = true,
                    itemId = playback.item.id,
                    isPaused = paused,
                    playMethod = playback.playMethod,
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                    isMuted = false,
                    positionTicks = JellyfinUrls.msToTicks(positionMs),
                    mediaSourceId = playback.mediaSourceId,
                    playSessionId = playback.playSessionId,
                ),
            )
        } catch (ex: Exception) {
            Timber.w("reportPlaybackProgress failed: %s", ex.javaClass.simpleName)
        }
    }

    /** Called when the player composable leaves the composition; uses the app's own scope. */
    fun reportStoppedInBackground(
        playback: PhonePlayback?,
        positionMs: Long,
    ) {
        if (playback == null) return
        scope.launch { reportPlaybackStopped(playback, positionMs) }
    }

    suspend fun reportPlaybackStopped(
        playback: PhonePlayback,
        positionMs: Long,
        failed: Boolean = false,
    ) {
        try {
            api.playStateApi.reportPlaybackStopped(
                PlaybackStopInfo(
                    itemId = playback.item.id,
                    mediaSourceId = playback.mediaSourceId,
                    positionTicks = JellyfinUrls.msToTicks(positionMs),
                    failed = failed,
                    playSessionId = playback.playSessionId,
                ),
            )
        } catch (ex: Exception) {
            Timber.w("reportPlaybackStopped failed: %s", ex.javaClass.simpleName)
        }
    }

    // endregion

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"

        private val ITEM_FIELDS =
            listOf(
                ItemFields.OVERVIEW,
                ItemFields.GENRES,
                ItemFields.PRIMARY_IMAGE_ASPECT_RATIO,
            )
    }
}
