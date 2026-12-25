package com.github.damontecres.wholphin.mobile.core

/**
 * Finds BetterWholphin TV sessions the phone can cast to and control.
 *
 * The phone finds a TV only through the server's read-only sessions list: no network discovery
 * and no peer-to-peer connection is needed. The TV app registers with the client name "Wholphin";
 * the phone registers as "Wholphin Mobile", so the two never mistake each other for the TV.
 */
object SessionDiscovery {
    const val TV_CLIENT_NAME = "Wholphin"
    const val MOBILE_CLIENT_NAME = "Wholphin Mobile"

    private val tvDeviceTypes = listOf("tv", "leanback", "television", "firetv", "fire tv", "androidtv")
    private val mobileDeviceTypes = listOf("mobile", "phone", "tablet")

    private fun String.containsAny(needles: List<String>): Boolean =
        needles.any { contains(it, ignoreCase = true) }

    fun isMobileClient(snapshot: SessionSnapshot): Boolean {
        val client = snapshot.client.orEmpty()
        val deviceType = snapshot.deviceType.orEmpty()
        return client.contains("mobile", ignoreCase = true) ||
            deviceType.containsAny(mobileDeviceTypes)
    }

    /**
     * True when the session looks like the BetterWholphin TV app.
     *
     * A Wholphin client that is not the phone counts, and so does any TV-typed session that
     * advertises media control (so a renamed build or a Fire TV still shows up).
     */
    fun isWholphinTv(snapshot: SessionSnapshot): Boolean {
        if (isMobileClient(snapshot)) return false
        val client = snapshot.client.orEmpty()
        val deviceName = snapshot.deviceName.orEmpty()
        val deviceType = snapshot.deviceType.orEmpty()
        val looksWholphin = client.contains("wholphin", ignoreCase = true) ||
            deviceName.contains("wholphin", ignoreCase = true)
        val looksTv = deviceType.containsAny(tvDeviceTypes)
        return looksWholphin || (looksTv && snapshot.supportsMediaControl)
    }

    fun discover(
        sessions: List<SessionSnapshot>,
        ownDeviceId: String?,
    ): List<TvDevice> {
        val candidates =
            sessions
                .filter { session ->
                    val id = session.id
                    id != null &&
                        !id.isBlank() &&
                        session.deviceId != ownDeviceId &&
                        isWholphinTv(session) &&
                        (session.supportsMediaControl ||
                            session.client.orEmpty().contains("wholphin", ignoreCase = true))
                }.map { session ->
                    val nowPlayingId = session.nowPlayingItemId
                    TvDevice(
                        id = session.id.orEmpty(),
                        deviceId = session.deviceId,
                        deviceName =
                            session.deviceName.orEmpty().ifBlank {
                                session.client.orEmpty().ifBlank { "Wholphin TV" }
                            },
                        client = session.client,
                        userName = session.userName,
                        nowPlayingItemId = nowPlayingId,
                        nowPlayingTitle = session.nowPlayingTitle,
                        nowPlayingType = session.nowPlayingType,
                        nowPlayingDurationMs = session.nowPlayingDurationMs,
                        positionMs = session.positionMs ?: 0L,
                        durationMs = session.nowPlayingDurationMs,
                        paused = session.paused,
                        volumeLevel = session.volumeLevel,
                        muted = session.muted,
                        canSeek = session.canSeek,
                        lastActivityEpochMs = session.lastActivityEpochMs,
                    )
                }
        return candidates.sortedWith(
            compareByDescending<TvDevice> { it.hasNowPlaying }
                .thenByDescending { it.lastActivityEpochMs ?: 0L }
                .thenBy { it.deviceName.lowercase() },
        )
    }
}
