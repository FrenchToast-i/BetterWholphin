package com.github.damontecres.wholphin.test

import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.getDownloadUrl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.nio.file.Paths
import kotlin.io.path.readText

class TestUpdateChecker {
    lateinit var releaseJson: JsonObject
    val assetsJson: JsonArray by lazy { releaseJson["assets"]!!.jsonArray }

    lateinit var releaseV108Json: JsonObject
    val assetsV108Json: JsonArray by lazy { releaseV108Json["assets"]!!.jsonArray }

    private fun read(filename: String): JsonObject {
        val resource = javaClass.classLoader?.getResource(filename)
        Assert.assertNotNull(resource)
        val fileContents = Paths.get(resource!!.toURI()).readText()
        return Json.parseToJsonElement(fileContents).jsonObject
    }

    @Before
    fun setup() {
        releaseJson = read("release_develop.json")
    }

    @Test
    fun `Update check is due when never checked`() {
        Assert.assertTrue(UpdateChecker.isUpdateCheckDue(0L, 1_000L, 12))
    }

    @Test
    fun `Update check is not due within the threshold`() {
        val now = 1_000_000_000L
        Assert.assertFalse(UpdateChecker.isUpdateCheckDue(now - 11 * 3_600_000L, now, 12))
    }

    @Test
    fun `Update check is due after the threshold`() {
        val now = 1_000_000_000L
        Assert.assertTrue(UpdateChecker.isUpdateCheckDue(now - 12 * 3_600_000L, now, 12))
    }

    @Test
    fun `Update check is due when the clock moved backwards`() {
        val now = 1_000_000_000L
        Assert.assertTrue(UpdateChecker.isUpdateCheckDue(now + 60_000L, now, 12))
    }

    /*
     * The develop release also carried `Wholphin-release.apk` and `Wholphin-debug-arm64-v8a.apk`.
     * Neither is a name this app or the fork's release workflow produces any more, and the debug
     * split disagrees with `fork-release.yml` (which ships one `Wholphin-debug.apk`), so the tests
     * now cover the names that actually exist: the split named by the device's own ABI, then the
     * universal build.
     */
    @Test
    fun `Release chooses release`() {
        val url = getDownloadUrl(assetsJson, false, listOf())
        Assert.assertEquals("https://github.com/damontecres/Wholphin/releases/download/develop/Wholphin-release.apk", url)
    }

    @Test
    fun `Choose abi`() {
        val url = getDownloadUrl(assetsJson, false, listOf("arm64-v8a"))
        Assert.assertEquals("https://github.com/damontecres/Wholphin/releases/download/develop/Wholphin-release.apk", url)
    }

    @Test
    fun `Choose unknown abi`() {
        val url = getDownloadUrl(assetsJson, false, listOf("unknown"))
        Assert.assertEquals("https://github.com/damontecres/Wholphin/releases/download/develop/Wholphin-release.apk", url)
    }

    @Test
    fun `Debug chooses debug`() {
        val url = getDownloadUrl(assetsJson, true, listOf())
        Assert.assertEquals("https://github.com/damontecres/Wholphin/releases/download/develop/Wholphin-debug.apk", url)
    }

    /** A debug package gets the one debug APK the release carries, whatever its ABI. */
    @Test
    fun `Choose debug abi`() {
        val url = getDownloadUrl(assetsJson, true, listOf("arm64-v8a"))
        Assert.assertEquals("https://github.com/damontecres/Wholphin/releases/download/develop/Wholphin-debug.apk", url)
    }

    @Test
    fun `Test regular release`() {
        releaseV108Json = read("release_v108.json")
        getDownloadUrl(assetsV108Json, false, listOf("arm64-v8a")).let { url ->
            Assert.assertEquals(
                "https://github.com/damontecres/Wholphin/releases/download/v1.0.8/Wholphin-arm64-v8a.apk",
                url,
            )
        }
        getDownloadUrl(assetsV108Json, false, listOf("armeabi-v7a")).let { url ->
            Assert.assertEquals(
                "https://github.com/damontecres/Wholphin/releases/download/v1.0.8/Wholphin-armeabi-v7a.apk",
                url,
            )
        }
        getDownloadUrl(assetsV108Json, false, emptyList()).let { url ->
            Assert.assertEquals(
                "https://github.com/damontecres/Wholphin/releases/download/v1.0.8/Wholphin.apk",
                url,
            )
        }
        getDownloadUrl(assetsV108Json, true, listOf("arm64-v8a")).let { url ->
            Assert.assertNull(url)
        }
    }

    /**
     * The fork's own release, by the names `fork-release.yml` publishes. A device reports every ABI
     * it supports, and the old split suffix took that whole list (`-arm64-v8a,armeabi-v7a`) as one
     * name, so every real install saw an update with no download URL.
     */
    @Test
    fun `The fork's release has a file for a real device`() {
        val assets = read("release_v180.json")["assets"]!!.jsonArray
        val phone = listOf("arm64-v8a", "armeabi-v7a", "armeabi")
        Assert.assertEquals(
            "https://github.com/FrenchToast-i/BetterWholphin/releases/download/v1.8.0/Wholphin-arm64-v8a.apk",
            getDownloadUrl(assets, false, phone),
        )

        val tv = listOf("armeabi-v7a", "armeabi")
        Assert.assertEquals(
            "https://github.com/FrenchToast-i/BetterWholphin/releases/download/v1.8.0/Wholphin-armeabi-v7a.apk",
            getDownloadUrl(assets, false, tv),
        )

        // No split for this ABI: the universal build is the only installable file.
        Assert.assertEquals(
            "https://github.com/FrenchToast-i/BetterWholphin/releases/download/v1.8.0/Wholphin.apk",
            getDownloadUrl(assets, false, listOf("x86")),
        )
    }

    /** A debug package's updater asks for `Wholphin-debug.apk`; the tag's release now carries it. */
    @Test
    fun `A debug build finds the debug APK`() {
        val asset =
            """{"name":"Wholphin-debug.apk","browser_download_url":"https://example/Wholphin-debug.apk"}"""
        val assets = Json.parseToJsonElement("[$asset]").jsonArray
        Assert.assertEquals(
            "https://example/Wholphin-debug.apk",
            getDownloadUrl(assets, true, listOf("arm64-v8a")),
        )
    }

    /** The phone app must pick its own asset, never the TV debug APK beside it. */
    @Test
    fun `A mobile build finds the mobile APK`() {
        val tv =
            """{"name":"Wholphin-debug.apk","browser_download_url":"https://example/Wholphin-debug.apk"}"""
        val mobile =
            """{"name":"Wholphin-Mobile-debug.apk","browser_download_url":"https://example/Wholphin-Mobile-debug.apk"}"""
        val assets = Json.parseToJsonElement("[$tv,$mobile]").jsonArray
        Assert.assertEquals(
            "https://example/Wholphin-Mobile-debug.apk",
            getDownloadUrl(assets, true, listOf("arm64-v8a"), mobile = true),
        )
        Assert.assertEquals(
            "https://example/Wholphin-debug.apk",
            getDownloadUrl(assets, true, listOf("arm64-v8a")),
        )
    }

    /** A release without the phone APK is not an update for the phone app. */
    @Test
    fun `A mobile build ignores a release without the mobile APK`() {
        val tv =
            """{"name":"Wholphin.apk","browser_download_url":"https://example/Wholphin.apk"}"""
        val assets = Json.parseToJsonElement("[$tv]").jsonArray
        Assert.assertNull(getDownloadUrl(assets, false, listOf("arm64-v8a"), mobile = true))
        Assert.assertEquals(
            "https://example/Wholphin.apk",
            getDownloadUrl(assets, false, listOf("arm64-v8a")),
        )
    }
}
