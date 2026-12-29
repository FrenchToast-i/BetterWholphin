package com.github.damontecres.wholphin.services

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.UpdateChecker.Companion.ASSET_NAME
import com.github.damontecres.wholphin.services.UpdateChecker.Companion.MOBILE_ASSET_NAME
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.Version
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours

/**
 * Checks if an app update is available
 */
@Singleton
class UpdateChecker
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:StandardOkHttpClient private val okHttpClient: OkHttpClient,
    ) {
        companion object {
            const val ASSET_NAME = "Wholphin"
            const val MOBILE_ASSET_NAME = "Wholphin-Mobile-debug.apk"

            /** The phone module compiles this source under the `mobile` build flavor. */
            val IS_MOBILE = BuildConfig.FLAVOR == "mobile"
            val APK_NAME = if (IS_MOBILE) MOBILE_ASSET_NAME else "$ASSET_NAME.apk"

            private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

            private val NOTE_REGEX = Regex("<!-- app-note:(.+) -->")

            val ACTIVE = BuildConfig.UPDATING_ENABLED

            /**
             * Whether an automatic update check is due. A clock that moved backwards also
             * counts as due, otherwise a corrected clock can suppress checks until it catches
             * up again.
             */
            internal fun isUpdateCheckDue(
                lastCheckMillis: Long,
                nowMillis: Long,
                thresholdHours: Long,
            ): Boolean {
                if (lastCheckMillis <= 0L || nowMillis < lastCheckMillis) return true
                val thresholdMillis = thresholdHours.coerceAtLeast(0L) * 60L * 60L * 1000L
                return nowMillis - lastCheckMillis >= thresholdMillis
            }
        }

        /**
         * If the app hasn't recently checked, check for any updates and if there is one, show a toast message
         *
         * This is safe to call many times because it will only show the toast at most once every 12 hours
         */
        suspend fun maybeShowUpdateToast(
            updateUrl: String,
            showNegativeToast: Boolean = false,
        ) {
            val pref = PreferenceManager.getDefaultSharedPreferences(context)
            val now = Date()
            val lastUpdateCheckThreshold =
                pref
                    .getLong(context.getString(R.string.pref_key_update_last_check_threshold), 12)
                    .hours
            val lastUpdateCheck =
                pref.getLong(
                    context.getString(R.string.pref_key_update_last_check),
                    0,
                )
            // This runs from onStart, so without a throttle it asked GitHub on every launch.
            // The unauthenticated API allows 60 requests an hour; a viewer flicking between
            // the launcher and the app can exhaust that and then see no updates at all. A
            // manual check always runs.
            if (!showNegativeToast &&
                !isUpdateCheckDue(lastUpdateCheck, now.time, lastUpdateCheckThreshold.inWholeHours)
            ) {
                Timber.v("Skipping update check, last was ${now.time - lastUpdateCheck}ms ago")
                return
            }
            val installedVersion = getInstalledVersion()
            val latestRelease = getLatestRelease(updateUrl)
            if (latestRelease != null) {
                // Record the completed check, not just a positive result. A request that found
                // nothing used to leave the timestamp at zero, so every launch asked again.
                pref.edit {
                    putLong(context.getString(R.string.pref_key_update_last_check), now.time)
                }
            }
            if (latestRelease != null && latestRelease.version.isGreaterThan(installedVersion)) {
                Timber.v("Update available $installedVersion => ${latestRelease.version}")
                showToast(
                    context,
                    "Update available: $installedVersion => ${latestRelease.version}!",
                    Toast.LENGTH_LONG,
                )
            } else {
                Timber.v("No update available for $installedVersion")
                if (showNegativeToast) {
                    showToast(
                        context,
                        "No updates available, $installedVersion is the latest!",
                        Toast.LENGTH_LONG,
                    )
                }
            }
        }

        /**
         * Get the currently installed version
         */
        fun getInstalledVersion(): Version {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            return Version.tryFromString(pkgInfo.versionName) ?: Version(0, 0, 0)
        }

        /**
         * Whether Android will let this app hand an APK to the package installer. API 26 gates
         * that behind the per-app "Install unknown apps" switch, which the installer itself
         * only reports after an APK has already been downloaded.
         */
        fun canInstallPackages(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                context.packageManager.canRequestPackageInstalls()

        /**
         * Open the per-app "Install unknown apps" screen, which is where a viewer allows the
         * in-app updater.
         */
        fun openInstallPermissionSettings() {
            val intent =
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .setData(Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (ex: Exception) {
                Timber.w(ex, "Could not open install permission settings")
                Toast.makeText(
                    context,
                    "Allow app installs for ${context.getString(R.string.app_name)} in system settings",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }

        suspend fun getRelease(version: Version): Release? {
            // The fork's own repository, matching the default update URL in
            // [com.github.damontecres.wholphin.preferences.AppPreference.UpdateUrl]. A build
            // published from here must never announce an upstream release as an update: the
            // signature would not match and the install would be refused.
            val url =
                "https://api.github.com/repos/FrenchToast-i/BetterWholphin/releases/tags/v${version.major}.${version.minor}.${version.patch}"
            return withContext(WholphinDispatchers.IO) {
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .get()
                        .build()
                getRelease(request)
            }
        }

        /**
         * Get the latest released version
         */
        suspend fun getLatestRelease(updateUrl: String): Release? =
            withContext(WholphinDispatchers.IO) {
                if (IS_MOBILE) {
                    // The phone APK is attached to the normal TV release, but a phone-only
                    // release tagged `mobile-v*` may sort ahead of it without being marked
                    // latest. Walk the release list and take the newest release that actually
                    // carries the phone APK.
                    val listUrl = releasesListUrl(updateUrl)
                    if (listUrl != null) {
                        val request =
                            Request
                                .Builder()
                                .url(listUrl)
                                .get()
                                .build()
                        return@withContext okHttpClient.newCall(request).execute().use { it ->
                            if (!it.isSuccessful) {
                                Timber.w("Update check failed ${it.code}: ${it.message}")
                                return@use null
                            }
                            val releases = Json.parseToJsonElement(it.body.string()).jsonArray
                            releases
                                .mapNotNull { element -> element as? JsonObject }
                                .filter { element ->
                                    element["draft"]?.jsonPrimitive?.booleanOrNull != true &&
                                        element["prerelease"]?.jsonPrimitive?.booleanOrNull != true
                                }.mapNotNull { element -> parseRelease(element) }
                                .firstOrNull()
                        }
                    }
                }
                val request =
                    Request
                        .Builder()
                        .url(updateUrl)
                        .get()
                        .build()
                getRelease(request)
            }

        /** Turns the configured `/releases/latest` URL into a release list URL. */
        private fun releasesListUrl(updateUrl: String): String? {
            val trimmed = updateUrl.trim().trimEnd('/')
            if (!trimmed.endsWith("/releases/latest")) return null
            return trimmed.removeSuffix("/latest") + "?per_page=30"
        }

        private fun getRelease(request: Request): Release? {
            return okHttpClient.newCall(request).execute().use {
                if (it.isSuccessful) {
                    val result = Json.parseToJsonElement(it.body.string()).jsonObject
                    parseRelease(result)
                } else {
                    Timber.w("Update check failed ${it.code}: ${it.message}")
                    null
                }
            }
        }

        private fun parseRelease(result: JsonObject): Release? {
            val name = result["name"]?.jsonPrimitive?.contentOrNull
            val tagName = result["tag_name"]?.jsonPrimitive?.contentOrNull
            val version = parseVersion(name) ?: parseVersion(tagName)
            val publishedAt = result["published_at"]?.jsonPrimitive?.contentOrNull
            val body = result["body"]?.jsonPrimitive?.contentOrNull
            val downloadUrl =
                result["assets"]
                    ?.jsonArray
                    // A release with no installable file is reported as "no update" rather
                    // than offered as an update whose download does nothing.
                    ?.let { assets -> getDownloadUrl(assets, BuildConfig.DEBUG, mobile = IS_MOBILE) }
            Timber.v("version=$version, downloadUrl=$downloadUrl")
            if (version != null && downloadUrl == null) {
                Timber.w("Update $version has no installable APK; ignoring it")
                return null
            }
            if (version != null) {
                val notes =
                    if (body.isNotNullOrBlank()) {
                        NOTE_REGEX
                            .findAll(body)
                            .map { m ->
                                m.groupValues[1]
                            }.toList()
                    } else {
                        emptyList()
                    }
                return Release(version, downloadUrl, publishedAt, body, notes)
            } else {
                Timber.w("Update version parsing failed. name=$name tag=$tagName")
            }
            return null
        }

        /** Parses `v1.2.3` or a phone tag like `mobile-v1.2.3`. */
        private fun parseVersion(value: String?): Version? {
            val trimmed = value?.trim() ?: return null
            val withoutPrefix = if (trimmed.startsWith("mobile-")) trimmed.removePrefix("mobile-") else trimmed
            return Version.tryFromString(withoutPrefix)
        }

        /**
         * Download and install an update
         */
        @SuppressLint("RequestInstallPackagesPolicy")
        suspend fun installRelease(
            release: Release,
            callback: DownloadCallback,
        ) {
            withContext(WholphinDispatchers.IO) {
                cleanup()
                val request =
                    Request
                        .Builder()
                        .url(release.downloadUrl!!)
                        .get()
                        .build()
                okHttpClient.newCall(request).execute().use {
                    if (it.isSuccessful) {
                        Timber.v("Request successful for ${release.downloadUrl}")
                        callback.contentLength(it.body.contentLength())
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val contentValues =
                                ContentValues().apply {
                                    put(MediaStore.MediaColumns.DISPLAY_NAME, APK_NAME)
                                    put(MediaStore.MediaColumns.MIME_TYPE, APK_MIME_TYPE)
                                    put(
                                        MediaStore.MediaColumns.RELATIVE_PATH,
                                        Environment.DIRECTORY_DOWNLOADS,
                                    )
                                }
                            val resolver = context.contentResolver
                            val uri =
                                resolver.insert(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    contentValues,
                                )
                            if (uri != null) {
                                it.body.byteStream().use { input ->
                                    resolver.openOutputStream(uri).use { output ->
                                        copyTo(input, output!!, callback = callback)
                                    }
                                }

                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.setDataAndType(uri, APK_MIME_TYPE)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } else {
                                Timber.e("Resolver URI is null, trying fallback")
//                                showToast(context, "Unable to download the apk")
                                val targetFile = fallbackDownload(it, callback)
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.setDataAndType(
                                    FileProvider.getUriForFile(
                                        context,
                                        context.packageName + ".provider",
                                        targetFile,
                                    ),
                                    APK_MIME_TYPE,
                                )
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        } else {
                            val targetFile = fallbackDownload(it, callback)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.setDataAndType(
                                    FileProvider.getUriForFile(
                                        context,
                                        context.packageName + ".provider",
                                        targetFile,
                                    ),
                                    APK_MIME_TYPE,
                                )
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            } else {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.setDataAndType(Uri.fromFile(targetFile), APK_MIME_TYPE)
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        }
                    } else {
                        Timber.v("Request failed for ${release.downloadUrl}: ${it.code}")
                        showToast(context, "Error downloading the apk: ${it.code}")
                    }
                }
            }
        }

        private suspend fun fallbackDownload(
            response: Response,
            callback: DownloadCallback,
        ): File {
            val downloadDir =
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadDir.mkdirs()
            val targetFile = File(downloadDir, APK_NAME)
            targetFile.outputStream().use { output ->
                response.body.byteStream().use { input ->
                    copyTo(input, output, callback = callback)
                }
            }
            return targetFile
        }

        /**
         * Check if the app has permission to write the download
         */
        fun hasPermissions(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                (
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ) == PackageManager.PERMISSION_GRANTED &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                        ) == PackageManager.PERMISSION_GRANTED
                )

        /**
         * Delete previously downloaded APKs
         */
        fun cleanup() {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver
                        .query(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            arrayOf(
                                MediaStore.MediaColumns._ID,
                                MediaStore.Files.FileColumns.DISPLAY_NAME,
                            ),
                            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?",
                            arrayOf(context.getString(R.string.app_name) + "%", APK_MIME_TYPE),
                            null,
                        )?.use { cursor ->
                            while (cursor.moveToNext()) {
                                val id = cursor.getString(0)
                                val displayName = cursor.getString(1)
                                Timber.v("id=$id, displayName=$displayName")
                            }
                        }
                    val deletedRows =
                        context.contentResolver.delete(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?",
                            arrayOf("$ASSET_NAME%", APK_MIME_TYPE),
                        )
                    Timber.i("Deleted $deletedRows rows")
                } else {
                    val downloadDir =
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val targetFile = File(downloadDir, APK_NAME)
                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Exception during cleanup")
            }
        }
    }

@Serializable
data class Release(
    val version: Version,
    val downloadUrl: String?,
    val publishedAt: String?,
    val body: String?,
    val notes: List<String>,
) {
    val content =
        "# ${version}\n" +
            (
                (notes.joinToString("\n").takeIf { it.isNotNullOrBlank() } ?: "") +
                    (body ?: "")
            ).replace(
                Regex("https://github.com/\\w*/\\w+/pull/(\\d+)"),
                "#$1",
            )
                // Remove the last line for full changelog since it's just a link
                .replace(Regex("\\*\\*Full Changelog\\*\\*.*"), "")
}

interface DownloadCallback {
    fun contentLength(contentLength: Long)

    fun bytesDownloaded(bytes: Long)
}

suspend fun copyTo(
    input: InputStream,
    out: OutputStream,
    bufferSize: Int = 64 * 1024,
    callback: DownloadCallback,
): Long =
    withContext(WholphinDispatchers.IO) {
        var bytesCopied: Long = 0
        val buffer = ByteArray(bufferSize)
        var bytes = input.read(buffer)
        while (bytes >= 0) {
            out.write(buffer, 0, bytes)
            bytesCopied += bytes
            callback.bytesDownloaded(bytesCopied)
            bytes = input.read(buffer)
        }
        return@withContext bytesCopied
    }

fun getDownloadUrl(
    assets: JsonArray,
    debug: Boolean,
    supportedABIs: List<String> = Build.SUPPORTED_ABIS.toList(),
    mobile: Boolean = false,
): String? {
    val names = assets.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
    if (mobile) {
        // The phone app has one debug-signed APK, named after the mobile module, in every
        // release beside the TV APKs. It must never match the TV `Wholphin-debug.apk`.
        return assets.find(MOBILE_ASSET_NAME)?.url()
    }
    val releaseSuffix = if (debug) "-debug" else "-release"
    val debugAsset = names.firstOrNull { it == "$ASSET_NAME$releaseSuffix.apk" }
    if (debug) return assets.find(debugAsset)?.url()

    /*
     * The release APKs are named `Wholphin-<abi>.apk`, with the universal build at `Wholphin.apk`.
     * The device's own ABI is asked for first and falls back to the universal build, which runs
     * everywhere; only then is an unmatched build offered, because the package installer refuses
     * an APK without the device's native libraries.
     *
     * AAPT2 gives a build a single ABI when the APK carries one, so the split suffixes are the
     * only ones this can match: the release's universal APK names every ABI (`arm64-v8a,
     * armeabi-v7a`), which is not an asset name and never matched, and every device was told
     * there was an update with no file to download.
     */
    val preferredNames =
        buildList {
            supportedABIs.firstOrNull()?.takeIf { it.isNotNullOrBlank() }?.let { add("$ASSET_NAME-$it.apk") }
            add("$ASSET_NAME.apk")
        }
    // Older releases also carried `Wholphin-release.apk` and debug builds; the installable ones
    // are the plain and split release names, so a version-suffixed build log or a debug APK is
    // never chosen for a release install.
    // Exclude the phone APK so a TV build can never pick it as its last resort.
    val plain = Regex("^$ASSET_NAME(-[a-z0-9_]+)?\\.apk$")
    val lastResort = names.firstOrNull { plain.matches(it) && !it.contains("debug") }
        ?: names.firstOrNull { plain.matches(it) && it != MOBILE_ASSET_NAME }
    return preferredNames.firstNotNullOfOrNull { name -> assets.find(name)?.url() }
        ?: assets.find(lastResort)?.url()
}

/** The download URL of an asset, or null when the release has none. */
private fun JsonElement?.url(): String? = this?.jsonObject?.get("browser_download_url")?.jsonPrimitive?.contentOrNull

private fun JsonArray.find(name: String?): JsonElement? =
    name?.let { wanted ->
        firstOrNull { asset -> asset.jsonObject["name"]?.jsonPrimitive?.contentOrNull == wanted }
    }
