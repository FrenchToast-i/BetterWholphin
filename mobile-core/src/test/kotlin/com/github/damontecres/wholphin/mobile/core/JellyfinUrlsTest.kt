package com.github.damontecres.wholphin.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Test

class JellyfinUrlsTest {
    @Test
    fun normalizesServerUrls() {
        assertEquals("http://192.168.1.88:5055", JellyfinUrls.normalizeServerUrl("192.168.1.88:5055/"))
        assertEquals("https://media.example.com", JellyfinUrls.normalizeServerUrl(" https://media.example.com/ "))
        assertEquals("http://host", JellyfinUrls.normalizeServerUrl("http://host"))
        assertEquals("", JellyfinUrls.normalizeServerUrl("  "))
    }

    @Test
    fun buildsImageUrlWithKeyAndTag() {
        val url = JellyfinUrls.imageUrl("http://host", "item-1", "Backdrop", "abc", 1280, "secret")
        assertEquals("http://host/Items/item-1/Images/Backdrop?maxWidth=1280&tag=abc&quality=90&api_key=secret", url)
    }

    @Test
    fun buildsDirectStreamUrlWithQueryKey() {
        val url = JellyfinUrls.directStreamUrl("http://host", "item-1", "source-1", "secret")
        assertEquals(
            "http://host/Videos/item-1/stream?static=true&mediaSourceId=source-1&api_key=secret",
            url,
        )
    }

    @Test
    fun convertsTicksAndMilliseconds() {
        assertEquals(10_000_000L, JellyfinUrls.msToTicks(1_000L))
        assertEquals(1_000L, JellyfinUrls.ticksToMs(10_000_000L))
        assertEquals(0L, JellyfinUrls.ticksToMs(null))
    }

    @Test
    fun absoluteUrlKeepsExistingScheme() {
        assertEquals(
            "http://host/Playing/1",
            JellyfinUrls.absoluteUrl("http://host/", "/Playing/1"),
        )
        assertEquals(
            "https://other/path",
            JellyfinUrls.absoluteUrl("http://host", "https://other/path"),
        )
    }
}
