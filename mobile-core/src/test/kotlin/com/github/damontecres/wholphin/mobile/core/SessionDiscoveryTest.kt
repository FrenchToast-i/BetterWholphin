package com.github.damontecres.wholphin.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionDiscoveryTest {
    private fun tvSession(
        id: String = "tv-1",
        deviceId: String = "tv-device",
        client: String = "Wholphin",
        deviceName: String = "Living Room TV",
        deviceType: String = "AndroidTV",
        supportsMediaControl: Boolean = true,
        nowPlaying: String? = null,
        lastActivity: Long? = 100L,
        paused: Boolean = false,
    ) = SessionSnapshot(
        id = id,
        deviceId = deviceId,
        deviceName = deviceName,
        client = client,
        deviceType = deviceType,
        supportsMediaControl = supportsMediaControl,
        nowPlayingItemId = nowPlaying,
        lastActivityEpochMs = lastActivity,
        paused = paused,
    )

    @Test
    fun findsWholphinTvSession() {
        val found = SessionDiscovery.discover(listOf(tvSession()), ownDeviceId = "phone")
        assertEquals(1, found.size)
        assertEquals("tv-1", found.first().id)
        assertEquals("Living Room TV", found.first().displayName)
    }

    @Test
    fun ignoresOwnPhoneSession() {
        val phone =
            SessionSnapshot(
                id = "phone-session",
                deviceId = "phone",
                deviceName = "Pixel 9",
                client = "Wholphin Mobile",
                deviceType = "Android",
                supportsMediaControl = true,
            )
        val found = SessionDiscovery.discover(listOf(phone), ownDeviceId = "phone")
        assertTrue(found.isEmpty())
        assertTrue(SessionDiscovery.isMobileClient(phone))
        assertFalse(SessionDiscovery.isWholphinTv(phone))
    }

    @Test
    fun findsTvByDeviceTypeEvenWithDifferentClientName() {
        val renamed =
            tvSession(
                id = "renamed",
                client = "Some Fork",
                deviceName = "Bedroom",
                deviceType = "Leanback",
            )
        val found = SessionDiscovery.discover(listOf(renamed), ownDeviceId = "phone")
        assertEquals(1, found.size)
        assertEquals("renamed", found.first().id)
    }

    @Test
    fun ignoresNonTvSessions() {
        val xbox =
            SessionSnapshot(
                id = "xbox",
                deviceId = "xbox-device",
                deviceName = "Xbox",
                client = "Jellyfin Web",
                deviceType = "Xbox",
                supportsMediaControl = true,
            )
        assertTrue(SessionDiscovery.discover(listOf(xbox), ownDeviceId = "phone").isEmpty())
    }

    @Test
    fun ignoresSessionWithoutId() {
        val broken =
            SessionSnapshot(
                id = null,
                deviceId = "tv-device",
                deviceName = "Living Room TV",
                client = "Wholphin",
                deviceType = "AndroidTV",
                supportsMediaControl = true,
            )
        assertTrue(SessionDiscovery.discover(listOf(broken), ownDeviceId = "phone").isEmpty())
    }

    @Test
    fun ranksPlayingSessionsAndRecentOnesFirst() {
        val idle = tvSession(id = "idle", lastActivity = 500L)
        val playingOld = tvSession(id = "playing", nowPlaying = "item-1", lastActivity = 100L)
        val idleRecent = tvSession(id = "recent", lastActivity = 900L)
        val found =
            SessionDiscovery.discover(
                listOf(idleRecent, idle, playingOld),
                ownDeviceId = "phone",
            )
        assertEquals(listOf("playing", "recent", "idle"), found.map { it.id })
    }

    @Test
    fun carriesNowPlayingState() {
        val playing =
            tvSession(
                nowPlaying = "item-1",
                paused = true,
            )
        val device = SessionDiscovery.discover(listOf(playing), ownDeviceId = "phone").first()
        assertTrue(device.hasNowPlaying)
        assertEquals("item-1", device.nowPlayingItemId)
        assertTrue(device.paused)
    }
}
