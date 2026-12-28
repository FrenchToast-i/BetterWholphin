@file:Suppress("DEPRECATION")

package com.github.damontecres.wholphin.services

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.LibraryDisplayInfoDao
import com.github.damontecres.wholphin.data.MostRecentServer
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.PlaybackLanguageChoiceDao
import com.github.damontecres.wholphin.data.RememberedTabDao
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.data.ServerPreferencesDao
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.LibraryDisplayInfo
import com.github.damontecres.wholphin.data.model.NavDrawerPinnedItem
import com.github.damontecres.wholphin.data.model.PlaybackLanguageChoice
import com.github.damontecres.wholphin.data.model.RememberedTab
import com.github.damontecres.wholphin.data.model.SeerrServer
import com.github.damontecres.wholphin.data.model.SeerrUser
import com.github.damontecres.wholphin.data.model.SeriesTrackChoice
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything an export carries.
 *
 * The app preferences are kept as the raw protobuf bytes (Base64) so every existing and future
 * field travels without maintaining a second copy of the settings tree. The per-profile key-value
 * store, servers, saved logins, Seerr details, local home rows and per-user layout rows travel as
 * plain JSON so a person can see what the file contains.
 */
@Serializable
data class SettingsBackup(
    val format: String = SettingsBackupCodec.FORMAT,
    val version: Int = SettingsBackupCodec.VERSION,
    val exportedAt: String = "",
    val appVersion: String = "",
    val appPreferences: String = "",
    val keyValues: Map<String, String> = emptyMap(),
    val servers: List<JellyfinServer> = emptyList(),
    val users: List<JellyfinUser> = emptyList(),
    val seerrServers: List<SeerrServer> = emptyList(),
    val seerrUsers: List<SeerrUser> = emptyList(),
    val homeSettings: Map<String, String> = emptyMap(),
    val pinnedNavDrawerItems: List<NavDrawerPinnedItem> = emptyList(),
    val libraryDisplayInfo: List<LibraryDisplayInfo> = emptyList(),
    val rememberedTabs: List<RememberedTab> = emptyList(),
    val seriesTrackChoices: List<SeriesTrackChoice> = emptyList(),
    val playbackLanguageChoices: List<PlaybackLanguageChoice> = emptyList(),
    val activeServerId: String? = null,
    val activeUserId: String? = null,
) {
    fun summary(): BackupSummary =
        BackupSummary(
            profiles = users.size,
            servers = servers.size,
            seerrServers = seerrServers.size,
        )
}

data class BackupSummary(
    val profiles: Int,
    val servers: Int,
    val seerrServers: Int,
)

sealed interface ExportResult {
    data class Success(
        val location: String,
        val summary: BackupSummary,
    ) : ExportResult

    data class Error(
        val detail: String,
    ) : ExportResult
}

sealed interface ImportResult {
    data object NotFound : ImportResult

    data class Success(
        val summary: BackupSummary,
    ) : ImportResult

    data class Error(
        val kind: ImportError,
        val detail: String? = null,
    ) : ImportResult
}

enum class ImportError {
    INVALID_FILE,
    NEWER_VERSION,
    FAILED,
}

/** Thrown for a file that is not a settings export this build can read. */
class SettingsBackupFormatException(
    val newerVersion: Boolean = false,
    cause: Throwable? = null,
) : Exception(if (newerVersion) "Newer export version" else "Invalid export", cause)

/** Encoding and format checks for [SettingsBackup], kept free of Android dependencies for tests. */
object SettingsBackupCodec {
    const val FORMAT = "betterwholphin-settings"
    const val VERSION = 1

    val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun encode(backup: SettingsBackup): String = json.encodeToString(SettingsBackup.serializer(), backup)

    fun decode(text: String): SettingsBackup {
        val root =
            try {
                json.parseToJsonElement(text).jsonObject
            } catch (ex: Exception) {
                throw SettingsBackupFormatException(false, ex)
            }
        if (root["format"]?.jsonPrimitive?.contentOrNull != FORMAT) {
            throw SettingsBackupFormatException(false)
        }
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: throw SettingsBackupFormatException(false)
        if (version > VERSION) {
            throw SettingsBackupFormatException(true)
        }
        if (root["appPreferences"]?.jsonPrimitive?.contentOrNull == null) {
            throw SettingsBackupFormatException(false)
        }
        return try {
            json.decodeFromString(SettingsBackup.serializer(), text)
        } catch (ex: Exception) {
            throw SettingsBackupFormatException(false, ex)
        }
    }

    fun encodePreferences(preferences: AppPreferences): String =
        Base64.encodeToString(preferences.toByteArray(), Base64.NO_WRAP)

    fun decodePreferences(text: String): AppPreferences =
        try {
            AppPreferences.parseFrom(Base64.decode(text, Base64.DEFAULT))
        } catch (ex: Exception) {
            throw SettingsBackupFormatException(false, ex)
        }
}

@Singleton
@Suppress("DEPRECATION")
class SettingsBackupService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val preferencesDataStore: DataStore<AppPreferences>,
        private val keyValueDataStore: DataStore<Preferences>,
        private val serverDao: JellyfinServerDao,
        private val serverPreferencesDao: ServerPreferencesDao,
        private val libraryDisplayInfoDao: LibraryDisplayInfoDao,
        private val rememberedTabDao: RememberedTabDao,
        private val seriesTrackChoiceDao: SeriesTrackChoiceDao,
        private val playbackLanguageChoiceDao: PlaybackLanguageChoiceDao,
        private val seerrServerDao: SeerrServerDao,
        private val mostRecentServerProvider: MostRecentServerProvider,
    ) {
        /** Save the current setup to Download/BetterWholphin/settings-export.json. */
        suspend fun exportToDefault(): ExportResult =
            withContext(WholphinDispatchers.IO) {
                try {
                    val backup = buildBackup()
                    val json = SettingsBackupCodec.encode(backup)
                    val location = writeExportFile(json)
                    ExportResult.Success(location, backup.summary())
                } catch (ex: Exception) {
                    Timber.w(ex, "Settings export failed")
                    ExportResult.Error(ex.message ?: ex.javaClass.simpleName)
                }
            }

        /**
         * Read the fixed export file and restore it. Returns [ImportResult.NotFound] when there is
         * no readable file at the default location, so the caller can offer a file picker.
         */
        suspend fun importFromDefault(): ImportResult =
            withContext(WholphinDispatchers.IO) {
                val text =
                    try {
                        readDefaultExport()
                    } catch (ex: Exception) {
                        Timber.w(ex, "Could not read settings export")
                        null
                    }
                if (text == null) {
                    ImportResult.NotFound
                } else {
                    importJson(text)
                }
            }

        /** Restore a file the viewer picked. */
        suspend fun importFromUri(uri: Uri): ImportResult =
            withContext(WholphinDispatchers.IO) {
                try {
                    val text =
                        context.contentResolver
                            .openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    if (text == null) {
                        ImportResult.Error(ImportError.INVALID_FILE)
                    } else {
                        importJson(text)
                    }
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not read selected settings export")
                    ImportResult.Error(ImportError.FAILED, ex.message ?: ex.javaClass.simpleName)
                }
            }

        internal suspend fun importJson(text: String): ImportResult {
            val backup =
                try {
                    SettingsBackupCodec.decode(text)
                } catch (ex: SettingsBackupFormatException) {
                    return ImportResult.Error(
                        if (ex.newerVersion) ImportError.NEWER_VERSION else ImportError.INVALID_FILE,
                    )
                }
            return try {
                applyBackup(backup)
                ImportResult.Success(backup.summary())
            } catch (ex: SettingsBackupFormatException) {
                ImportResult.Error(ImportError.INVALID_FILE)
            } catch (ex: Exception) {
                Timber.w(ex, "Settings import failed")
                ImportResult.Error(ImportError.FAILED, ex.message ?: ex.javaClass.simpleName)
            }
        }

        internal suspend fun buildBackup(): SettingsBackup {
            val appPrefs = preferencesDataStore.data.first()
            val keyValues =
                keyValueDataStore.data
                    .first()
                    .asMap()
                    .entries
                    .mapNotNull { (key, value) -> (value as? String)?.let { key.name to it } }
                    .toMap()
            val serverUsers = serverDao.getServers()
            val servers = serverUsers.map { it.server }
            val users = serverUsers.flatMap { it.users }
            val seerrServers = seerrServerDao.getServers()
            val homeSettings =
                homeSettingsDir()
                    .listFiles()
                    ?.filter { it.isFile }
                    ?.associate { it.name to it.readText(Charsets.UTF_8) }
                    ?: emptyMap()
            val libraryDisplay =
                users.flatMap { user ->
                    libraryDisplayInfoDao.getItems(user.rowId)
                }
            val rememberedTabs =
                users.flatMap { user ->
                    rememberedTabDao.getItems(user.rowId)
                }
            val seriesTrackChoices =
                users.flatMap { user ->
                    seriesTrackChoiceDao.getAll(user.rowId)
                }
            val active =
                when (val recent = mostRecentServerProvider.get()) {
                    MostRecentServer.None -> null to null
                    is MostRecentServer.Server -> recent.serverId.toString() to null
                    is MostRecentServer.ServerAndUser -> recent.serverId.toString() to recent.userId.toString()
                }
            return SettingsBackup(
                exportedAt = ZonedDateTime.now().toString(),
                appVersion = BuildConfig.VERSION_NAME,
                appPreferences = SettingsBackupCodec.encodePreferences(appPrefs),
                keyValues = keyValues,
                servers = servers,
                users = users,
                seerrServers = seerrServers.map { it.server },
                seerrUsers = seerrServers.flatMap { it.users },
                homeSettings = homeSettings,
                pinnedNavDrawerItems = serverPreferencesDao.getAllNavDrawerPinnedItems(),
                libraryDisplayInfo = libraryDisplay,
                rememberedTabs = rememberedTabs,
                seriesTrackChoices = seriesTrackChoices,
                playbackLanguageChoices = playbackLanguageChoiceDao.getAllItems(),
                activeServerId = active.first,
                activeUserId = active.second,
            )
        }

        internal suspend fun applyBackup(backup: SettingsBackup) {
            // Parse the preferences first: a corrupt blob must fail before anything is written.
            val restoredPreferences = SettingsBackupCodec.decodePreferences(backup.appPreferences)
            preferencesDataStore.updateData { restoredPreferences }

            keyValueDataStore.updateData { prefs ->
                val mutable = prefs.toMutablePreferences()
                backup.keyValues.forEach { (key, value) ->
                    mutable[stringPreferencesKey(key)] = value
                }
                mutable
            }

            val directory = homeSettingsDir()
            directory.mkdirs()
            backup.homeSettings.forEach { (name, content) ->
                // Only plain file names from the export directory are written back.
                if (name.matches(Regex("[A-Za-z0-9._-]+"))) {
                    File(directory, name).writeText(content, Charsets.UTF_8)
                }
            }

            val restoredUsersById = mutableMapOf<java.util.UUID, JellyfinUser>()
            backup.servers.forEach { server ->
                serverDao.addOrUpdateServer(server)
            }
            val userRowMap = mutableMapOf<Int, Int>()
            backup.users.forEach { user ->
                val saved = serverDao.addOrUpdateUser(user.copy(rowId = 0))
                userRowMap[user.rowId] = saved.rowId
                restoredUsersById[user.id] = saved
            }

            val pinned =
                backup.pinnedNavDrawerItems.mapNotNull { item ->
                    userRowMap[item.userId]?.let { item.copy(userId = it) }
                }
            if (pinned.isNotEmpty()) {
                serverPreferencesDao.saveNavDrawerPinnedItems(*pinned.toTypedArray())
            }
            backup.libraryDisplayInfo.forEach { item ->
                userRowMap[item.userId]?.let { userId ->
                    libraryDisplayInfoDao.saveItem(item.copy(userId = userId))
                }
            }
            backup.rememberedTabs
                .mapNotNull { tab -> userRowMap[tab.userId]?.let { tab.copy(userId = it) } }
                .takeIf { it.isNotEmpty() }
                ?.let { rememberedTabDao.saveAll(it) }
            backup.seriesTrackChoices
                .mapNotNull { choice -> userRowMap[choice.userId]?.let { choice.copy(userId = it) } }
                .groupBy { it.userId }
                .forEach { (_, choices) -> seriesTrackChoiceDao.save(choices) }
            backup.playbackLanguageChoices.forEach { choice ->
                userRowMap[choice.userId]?.let { userId ->
                    playbackLanguageChoiceDao.save(choice.copy(userId = userId))
                }
            }

            backup.seerrServers.forEach { seerrServer ->
                val existing = seerrServerDao.getServer(seerrServer.url)
                val serverId =
                    existing?.server?.id
                        ?: seerrServerDao
                            .addServer(
                                SeerrServer(
                                    url = seerrServer.url,
                                    name = seerrServer.name,
                                    version = seerrServer.version,
                                ),
                            ).let { inserted ->
                                if (inserted > 0) {
                                    inserted.toInt()
                                } else {
                                    seerrServerDao.getServer(seerrServer.url)?.server?.id ?: -1
                                }
                            }
                if (serverId != -1) {
                    backup.seerrUsers
                        .filter { it.serverId == seerrServer.id }
                        .forEach { seerrUser ->
                            val mappedUserRow = userRowMap[seerrUser.jellyfinUserRowId] ?: return@forEach
                            seerrServerDao.addUser(
                                seerrUser.copy(
                                    jellyfinUserRowId = mappedUserRow,
                                    serverId = serverId,
                                ),
                            )
                        }
                }
            }

            val activeServer: JellyfinServer? =
                backup.activeServerId?.let { id ->
                    backup.servers.firstOrNull { it.id.toString() == id }
                }
            val activeUser: JellyfinUser? =
                backup.activeUserId?.let { id ->
                    runCatching { restoredUsersById[java.util.UUID.fromString(id)] }.getOrNull()
                }
            when {
                activeServer != null && activeUser != null -> {
                    mostRecentServerProvider.save(CurrentUser(activeServer, activeUser))
                }

                activeServer != null -> {
                    mostRecentServerProvider.clearUser()
                }

                else -> {
                    mostRecentServerProvider.clear()
                }
            }
        }

        private fun homeSettingsDir(): File = File(context.filesDir, HOME_SETTINGS_DIR)

        private fun writeExportFile(jsonText: String): String {
            val bytes = jsonText.toByteArray(Charsets.UTF_8)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val selection =
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
                        "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val args = arrayOf(FILE_NAME, "${Environment.DIRECTORY_DOWNLOADS}/$DIRECTORY%")
                runCatching {
                    resolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, selection, args)
                }
                val values =
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                        put(MediaStore.MediaColumns.MIME_TYPE, JSON_MIME_TYPE)
                        put(
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            "${Environment.DIRECTORY_DOWNLOADS}/$DIRECTORY",
                        )
                    }
                val uri =
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("Could not create the export file in Downloads")
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IOException("Could not write the export file")
            } else {
                val dir =
                    File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        DIRECTORY,
                    )
                if (!dir.exists() && !dir.mkdirs()) {
                    throw IOException("Could not create the export folder in Downloads")
                }
                File(dir, FILE_NAME).writeBytes(bytes)
            }
            return DISPLAY_PATH
        }

        private fun readDefaultExport(): String? {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val projection =
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.RELATIVE_PATH,
                    )
                runCatching {
                    resolver
                        .query(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            projection,
                            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                            arrayOf(FILE_NAME),
                            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
                        )?.use { cursor ->
                            while (cursor.moveToNext()) {
                                val id = cursor.getLong(0)
                                val relativePath = cursor.getString(1) ?: ""
                                if (relativePath.isBlank() ||
                                    relativePath.contains(DIRECTORY, ignoreCase = true)
                                ) {
                                    val uri =
                                        android.content.ContentUris.withAppendedId(
                                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                            id,
                                        )
                                    val text =
                                        runCatching {
                                            resolver
                                                .openInputStream(uri)
                                                ?.bufferedReader(Charsets.UTF_8)
                                                ?.use { it.readText() }
                                        }.getOrNull()
                                    if (text != null) return text
                                }
                            }
                        }
                }.onFailure { Timber.w(it, "Could not query Downloads for the settings export") }
            }
            val file =
                File(
                    File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        DIRECTORY,
                    ),
                    FILE_NAME,
                )
            return try {
                if (file.exists()) file.readText(Charsets.UTF_8) else null
            } catch (ex: Exception) {
                Timber.w(ex, "Could not read the settings export from the file system")
                null
            }
        }

        companion object {
            const val DIRECTORY = "BetterWholphin"
            const val FILE_NAME = "settings-export.json"
            const val DISPLAY_PATH = "Download/BetterWholphin/settings-export.json"
            const val JSON_MIME_TYPE = "application/json"
            private const val HOME_SETTINGS_DIR = "home_settings"
        }
    }
