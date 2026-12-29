package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.HttpClientOptions
import org.jellyfin.sdk.api.client.extensions.authenticateUserByName
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Best-effort automatic setup for the household's local Jellyfin and Seerr servers.
 *
 * When the viewer has no server, no Seerr server or no signed-in profile yet, this tries the last
 * known LAN address, local network discovery (mDNS) and the usual `192.168.x.x` hosts on the
 * standard Jellyfin (8096) and Seerr (5055) ports. Every result is stored through the normal
 * repositories, so later launches use the remembered address and skip the search. Manual entry
 * always stays available: nothing here throws past the caller or blocks the setup screens.
 */
@Singleton
class LocalAutoSetupService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val jellyfin: Jellyfin,
        private val serverRepository: ServerRepository,
        private val serverDao: JellyfinServerDao,
        private val mostRecentServerProvider: MostRecentServerProvider,
        private val seerrServerRepository: SeerrServerRepository,
        private val seerrServerDao: SeerrServerDao,
    ) {
        private val shortTimeout =
            HttpClientOptions(
                requestTimeout = 2.seconds,
                connectTimeout = 800.milliseconds,
                socketTimeout = 2.seconds,
            )

        /**
         * Look for the household's Jellyfin server and save it when found.
         *
         * @return the saved server, or null when nothing was found (manual entry then stays)
         */
        suspend fun findJellyfinServer(onStatus: (String) -> Unit = {}): JellyfinServer? {
            try {
                // 1. Remembered addresses: the last used server and every server already stored.
                val remembered = LinkedHashSet<String>()
                when (val recent = mostRecentServerProvider.get()) {
                    is com.github.damontecres.wholphin.data.MostRecentServer.Server -> remembered += recent.serverUrl
                    is com.github.damontecres.wholphin.data.MostRecentServer.ServerAndUser -> remembered += recent.serverUrl
                    com.github.damontecres.wholphin.data.MostRecentServer.None -> {}
                }
                runCatching { serverDao.getServers().map { it.server.url } }
                    .getOrNull()
                    ?.let { remembered += it }
                for (url in remembered) {
                    probeJellyfin(url)?.let { saveFound(it); return it }
                }

                onStatus("Searching for Jellyfin on your local network…")

                // 2. Local network discovery (mDNS / SSDP) for a few seconds.
                val discovered = mutableListOf<String>()
                withTimeoutOrNull(2_500) {
                    jellyfin.discovery.discoverLocalServers().collect { server ->
                        if (server.address.isNotBlank()) discovered += server.address
                    }
                }
                for (url in discovered) {
                    probeJellyfin(url)?.let { saveFound(it); return it }
                }

                // 3. Usual LAN addresses: the current /24 subnet on port 8096 plus 192.168.1.88.
                onStatus("Scanning the local network for Jellyfin…")
                val candidates = LinkedHashSet<String>()
                candidates += LocalNetworkCandidates.KNOWN_JELLYFIN_URL
                candidates += LocalNetworkCandidates.urlsForPort(context, LocalNetworkCandidates.JELLYFIN_PORT)
                val foundUrl = firstReachable(candidates) { url -> probeJellyfin(url)?.url }
                if (foundUrl != null) {
                    probeJellyfin(foundUrl)?.let { saveFound(it); return it }
                }
                onStatus("No Jellyfin server found. Add one manually.")
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Auto discovery of Jellyfin failed")
                onStatus("No Jellyfin server found. Add one manually.")
            }
            return null
        }

        private suspend fun saveFound(server: JellyfinServer) {
            try {
                serverRepository.addAndChangeServer(server)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Could not save auto-discovered server")
            }
        }

        private suspend fun probeJellyfin(url: String): JellyfinServer? {
            val normalized = url.trim().trimEnd('/')
            if (normalized.isBlank()) return null
            return try {
                val api = jellyfin.createApi(normalized, httpClientOptions = shortTimeout)
                val info = api.systemApi.getPublicSystemInfo().content
                val id = info.id?.toUUIDOrNull() ?: return null
                val name = info.serverName?.takeIf { it.isNotBlank() } ?: return null
                JellyfinServer(
                    id = id,
                    name = name,
                    url = normalized,
                    version = info.version,
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Sign in automatically with an unprotected local account when possible.
         *
         * Tries a saved (protected-free) profile token first, then any public profile that the
         * server accepts with no password. Profiles with a PIN or login requirement are skipped so
         * the picker still asks for them.
         */
        suspend fun tryAutoSignIn(
            server: JellyfinServer,
            onStatus: (String?) -> Unit = {},
        ): Boolean {
            onStatus("Signing in automatically…")
            try {
                val knownUsers = serverDao.getServer(server.id)?.users.orEmpty()
                val savedCandidates =
                    knownUsers
                        .filter { !it.isProtected && it.accessToken.isNotNullOrBlank() }
                        .sortedByDescending { it.lastUsed }
                for (user in savedCandidates) {
                    try {
                        serverRepository.changeUser(server, user)
                        onStatus(null)
                        return true
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Saved profile auto sign-in failed")
                    }
                }

                val api = jellyfin.createApi(server.url, httpClientOptions = shortTimeout)
                val publicUsers =
                    try {
                        api.userApi.getPublicUsers().content
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (_: Exception) {
                        emptyList()
                    }
                for (publicUser in publicUsers) {
                    val known = knownUsers.firstOrNull { it.id == publicUser.id }
                    if (known != null) continue
                    val name = publicUser.name?.takeIf { it.isNotBlank() } ?: continue
                    try {
                        val auth by api.userApi.authenticateUserByName(name, "")
                        serverRepository.changeUser(server.url, auth, null)
                        onStatus(null)
                        return true
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (_: Exception) {
                        // Password required for this profile; leave it to the picker.
                    }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Automatic sign-in failed")
            }
            onStatus(null)
            return false
        }

        /**
         * Find the household's Seerr server and sign in with the local Jellyfin account.
         *
         * @return true when a Seerr connection is active and saved for this profile
         */
        suspend fun autoConfigureSeerr(onStatus: (String?) -> Unit = {}): Boolean {
            if (seerrServerRepository.isActive) return true
            val user = serverRepository.currentUser ?: return false
            val username = user.name.orEmpty()
            try {
                onStatus("Searching for Seerr on your local network…")
                val candidates = LinkedHashSet<String>()
                runCatching { seerrServerDao.getServers().map { it.server.url } }
                    .getOrNull()
                    ?.let { candidates += it }
                serverRepository.currentServer?.url?.let { jfUrl ->
                    siblingUrl(jfUrl, LocalNetworkCandidates.SEERR_PORT)?.let { candidates += it }
                }
                candidates += LocalNetworkCandidates.KNOWN_SEERR_URL
                candidates += LocalNetworkCandidates.urlsForPort(context, LocalNetworkCandidates.SEERR_PORT)

                val foundUrl =
                    firstReachable(candidates) { url ->
                        if (seerrServerRepository.probeServer(url)) url else null
                    }
                if (foundUrl != null) {
                    onStatus("Found Seerr. Signing in…")
                    if (seerrServerRepository.autoConnect(foundUrl, username)) {
                        onStatus(null)
                        return true
                    }
                }
                onStatus(null)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Auto configuration of Seerr failed")
                onStatus(null)
            }
            return false
        }

        private fun siblingUrl(
            jellyfinUrl: String,
            port: Int,
        ): String? {
            val parsed = jellyfinUrl.trim().toHttpUrlOrNull() ?: return null
            return parsed
                .newBuilder()
                .scheme("http")
                .port(port)
                .encodedPath("/")
                .build()
                .toString()
                .trimEnd('/')
        }

        private suspend fun firstReachable(
            candidates: Collection<String>,
            probe: suspend (String) -> String?,
        ): String? {
            if (candidates.isEmpty()) return null
            val semaphore = Semaphore(32)
            return channelFlow {
                coroutineScope {
                    val jobs =
                        candidates.map { url ->
                            launch {
                                val found =
                                    semaphore.withPermit {
                                        try {
                                            probe(url)
                                        } catch (ex: CancellationException) {
                                            throw ex
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                if (found != null) send(found)
                            }
                        }
                    jobs.forEach { it.join() }
                }
            }.firstOrNull()
        }
    }

/**
 * Pure helpers that turn local IPv4 addresses into the usual `http://a.b.c.N:port` candidates.
 */
object LocalNetworkCandidates {
    private const val MAX_PREFIXES = 3

    fun urlsForPort(
        context: Context,
        port: Int,
    ): List<String> = urlsForPort(localIpv4Addresses(), port)

    fun urlsForPort(
        addresses: List<String>,
        port: Int,
    ): List<String> {
        val prefixes = subnetPrefixes(addresses)
        val urls = LinkedHashSet<String>()
        for (prefix in prefixes) {
            for (host in 1..254) {
                urls += "http://$prefix.$host:$port"
            }
        }
        return urls.toList()
    }

    fun subnetPrefixes(addresses: List<String>): List<String> =
        addresses
            .mapNotNull { address ->
                val parts = address.trim().split('.')
                if (parts.size != 4) return@mapNotNull null
                val octets = parts.map { it.toIntOrNull() ?: return@mapNotNull null }
                if (octets.any { it !in 0..255 }) return@mapNotNull null
                // Loopback and link-local are not the household's LAN.
                if (octets[0] == 127 || (octets[0] == 169 && octets[1] == 254)) return@mapNotNull null
                "${octets[0]}.${octets[1]}.${octets[2]}"
            }.distinct()
            .take(MAX_PREFIXES)

    private fun localIpv4Addresses(): List<String> {
        val result = mutableListOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return result
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (address in iface.inetAddresses) {
                    if (address is Inet4Address && !address.isLoopbackAddress) {
                        address.hostAddress?.let { result += it }
                    }
                }
            }
        } catch (_: Exception) {
            // No network information; the known LAN address is still tried.
        }
        return result
    }

    const val JELLYFIN_PORT = 8096
    const val SEERR_PORT = 5055
    const val KNOWN_JELLYFIN_URL = "http://192.168.1.88:8096"
    const val KNOWN_SEERR_URL = "http://192.168.1.88:5055"
}
