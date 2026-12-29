package com.github.damontecres.wholphin.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkCandidatesTest {
    @Test
    fun subnetPrefixesKeepsLanOnly() {
        val prefixes =
            LocalNetworkCandidates.subnetPrefixes(
                listOf("192.168.1.88", "127.0.0.1", "169.254.10.2", "10.0.0.5", "not-an-ip"),
            )
        assertEquals(listOf("192.168.1", "10.0.0"), prefixes)
    }

    @Test
    fun urlsCoverTheHostRangeOnTheGivenPort() {
        val urls = LocalNetworkCandidates.urlsForPort(listOf("192.168.1.88"), 8096)
        assertEquals(254, urls.size)
        assertTrue(urls.contains("http://192.168.1.1:8096"))
        assertTrue(urls.contains("http://192.168.1.88:8096"))
        assertTrue(urls.contains("http://192.168.1.254:8096"))
        assertFalse(urls.contains("http://192.168.1.0:8096"))
        assertFalse(urls.contains("http://192.168.1.255:8096"))
    }

    @Test
    fun seerrUsesPort5055() {
        val urls = LocalNetworkCandidates.urlsForPort(listOf("10.0.0.5"), 5055)
        assertTrue(urls.contains("http://10.0.0.5:5055"))
    }
}
