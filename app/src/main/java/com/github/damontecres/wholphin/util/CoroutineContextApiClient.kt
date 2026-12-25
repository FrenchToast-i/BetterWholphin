package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.services.TappedSocketConnection
import com.github.damontecres.wholphin.services.WatchPartySocketTap
import kotlinx.coroutines.CoroutineScope
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.ApiClientFactory
import org.jellyfin.sdk.api.client.HttpClientOptions
import org.jellyfin.sdk.api.sockets.SocketConnection
import org.jellyfin.sdk.api.sockets.SocketConnectionFactory
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import kotlin.coroutines.CoroutineContext

/**
 * [ApiClientFactory] for the TV app that runs Jellyfin API requests on [coroutineContext] (via
 * the shared [CoroutineContextApiClient]) and mirrors socket frames to [socketTap] for Watch
 * Party.
 */
class CoroutineContextApiClientFactory(
    private val factory: OkHttpFactory,
    private val socketTap: WatchPartySocketTap,
    private val coroutineContext: CoroutineContext = WholphinDispatchers.IO,
) : ApiClientFactory,
    SocketConnectionFactory {
    override fun create(
        baseUrl: String?,
        accessToken: String?,
        clientInfo: ClientInfo,
        deviceInfo: DeviceInfo,
        httpClientOptions: HttpClientOptions,
        socketConnectionFactory: SocketConnectionFactory,
    ): ApiClient =
        CoroutineContextApiClient(
            factory.create(baseUrl, accessToken, clientInfo, deviceInfo, httpClientOptions, socketConnectionFactory),
            coroutineContext,
        )

    override fun create(
        clientOptions: HttpClientOptions,
        scope: CoroutineScope,
    ): SocketConnection = TappedSocketConnection(factory.create(clientOptions, scope), socketTap, scope)
}
