package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import com.github.damontecres.wholphin.data.AppDatabase
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.MostRecentServer
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.LibraryDisplayInfo
import com.github.damontecres.wholphin.data.model.NavDrawerPinnedItem
import com.github.damontecres.wholphin.data.model.NavPinType
import com.github.damontecres.wholphin.data.model.PlaybackLanguageChoice
import com.github.damontecres.wholphin.data.model.RememberedTab
import com.github.damontecres.wholphin.data.model.SeerrAuthMethod
import com.github.damontecres.wholphin.data.model.SeerrServer
import com.github.damontecres.wholphin.data.model.SeerrUser
import com.github.damontecres.wholphin.data.model.SeriesTrackChoice
import com.github.damontecres.wholphin.data.model.SeriesTrackChoiceType
import com.github.damontecres.wholphin.data.model.TrackChoiceParentType
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppPreferencesSerializer
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.preferences.ChristmasSnowLevel
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.preferences.updatePlaybackPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZonedDateTime
import java.util.UUID

@Suppress("DEPRECATION")
private class FakeMostRecentServerProvider(
    initial: MostRecentServer = MostRecentServer.None,
) : MostRecentServerProvider {
    var current: MostRecentServer = initial
        private set
    var saved: CurrentUser? = null
        private set

    override fun get(): MostRecentServer = current

    override suspend fun save(current: CurrentUser) {
        saved = current
        this.current = MostRecentServer.from(current)
    }

    override suspend fun clear() {
        current = MostRecentServer.None
        saved = null
    }

    override suspend fun clearUser() {
        saved = null
        current =
            when (val value = current) {
                is MostRecentServer.ServerAndUser -> MostRecentServer.Server(value.serverId, value.serverUrl)
                else -> value
            }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class SettingsBackupServiceTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder =
        TemporaryFolder
            .builder()
            .assureDeletion()
            .build()

    private val serverId = UUID.randomUUID()
    private val mainUserId = UUID.randomUUID()
    private val kidUserId = UUID.randomUUID()
    private val seriesId = UUID.randomUUID()

    private fun appPrefs(): AppPreferences =
        AppPreferences
            .newBuilder()
            .apply {
                interfacePreferences =
                    interfacePreferences
                        .toBuilder()
                        .setAppThemeColors(AppThemeColors.CHRISTMAS)
                        .setLiquidGlass(false)
                        .setTmdbApiKey("test-key-not-real")
                        .setChristmasLights(false)
                        .setChristmasSnow(ChristmasSnowLevel.CHRISTMAS_SNOW_HIGH)
                        .build()
                playbackPreferences =
                    playbackPreferences
                        .toBuilder()
                        .setSkipForwardMs(45_000)
                        .setAutoPlayNext(false)
                        .build()
            }.build()

    private fun sampleBackup(): SettingsBackup {
        val prefs = appPrefs()
        val server =
            JellyfinServer(
                id = serverId,
                name = "Home server",
                url = "http://192.168.1.50:8096",
                version = "10.11.6",
                lastUsed = ZonedDateTime.parse("2026-12-28T10:00:00Z"),
            )
        val mainUser =
            JellyfinUser(
                rowId = 1,
                id = mainUserId,
                name = "Main",
                serverId = serverId,
                accessToken = "token-main",
                pin = null,
                requireLogin = false,
                lastUsed = ZonedDateTime.parse("2026-12-28T10:00:00Z"),
                uiLanguage = "en",
            )
        val kidUser =
            JellyfinUser(
                rowId = 2,
                id = kidUserId,
                name = "Kid",
                serverId = serverId,
                accessToken = "token-kid",
                pin = "1234",
                requireLogin = false,
            )
        return SettingsBackup(
            exportedAt = "2026-12-28T12:00:00Z",
            appVersion = "1.25.4",
            appPreferences = SettingsBackupCodec.encodePreferences(prefs),
            keyValues = mapOf("$mainUserId" + "_accountPreferences" to """{"seerrEnabled":false}"""),
            servers = listOf(server),
            users = listOf(mainUser, kidUser),
            seerrServers = listOf(SeerrServer(id = 1, url = "http://192.168.1.50:5055", name = "Seerr")),
            seerrUsers =
                listOf(
                    SeerrUser(
                        jellyfinUserRowId = 1,
                        serverId = 1,
                        authMethod = SeerrAuthMethod.LOCAL,
                        username = "john",
                        password = "secret-password",
                        credential = null,
                    ),
                ),
            homeSettings = mapOf("home_settings_${mainUserId}.json" to """{"version":2,"rows":[]}"""),
            pinnedNavDrawerItems = listOf(NavDrawerPinnedItem(1, "lib-1", NavPinType.PINNED, 0)),
            libraryDisplayInfo =
                listOf(
                    LibraryDisplayInfo(
                        userId = 1,
                        itemId = "lib-1",
                        sort = ItemSortBy.SORT_NAME,
                        direction = SortOrder.ASCENDING,
                        filter = com.github.damontecres.wholphin.data.model.GetItemsFilter(),
                        viewOptions = null,
                    ),
                ),
            rememberedTabs = listOf(RememberedTab(1, "series-1", 2)),
            seriesTrackChoices =
                listOf(
                    SeriesTrackChoice(
                        userId = 1,
                        parentId = seriesId,
                        type = SeriesTrackChoiceType.SUBTITLE,
                        parentType = TrackChoiceParentType.SERIES,
                        itemId = UUID.randomUUID(),
                        language = "eng",
                        activation = com.github.damontecres.wholphin.data.model.ActivationFlag.ACTIVATED,
                        trackFlags = 0,
                    ),
                ),
            playbackLanguageChoices =
                listOf(
                    PlaybackLanguageChoice(
                        userId = 1,
                        seriesId = seriesId,
                        itemId = UUID.randomUUID(),
                        audioLanguage = "eng",
                        subtitleLanguage = "eng",
                        subtitlesDisabled = false,
                    ),
                ),
            activeServerId = serverId.toString(),
            activeUserId = mainUserId.toString(),
        )
    }

    @Test
    fun `codec round trips every section`() {
        val original = sampleBackup()
        val encoded = SettingsBackupCodec.encode(original)
        val decoded = SettingsBackupCodec.decode(encoded)
        assertEquals(original, decoded)
        assertEquals(
            appPrefs(),
            SettingsBackupCodec.decodePreferences(decoded.appPreferences),
        )
    }

    @Test
    fun `codec rejects wrong format, bad json and newer version`() {
        val notOurs = sampleBackup().copy(format = "something-else")
        try {
            SettingsBackupCodec.decode(SettingsBackupCodec.encode(notOurs))
            fail("wrong format should be rejected")
        } catch (ex: SettingsBackupFormatException) {
            assertTrue(!ex.newerVersion)
        }
        try {
            SettingsBackupCodec.decode("not json at all")
            fail("bad json should be rejected")
        } catch (ex: SettingsBackupFormatException) {
            assertTrue(!ex.newerVersion)
        }
        val newer = sampleBackup().copy(version = SettingsBackupCodec.VERSION + 1)
        try {
            SettingsBackupCodec.decode(SettingsBackupCodec.encode(newer))
            fail("newer export should be rejected")
        } catch (ex: SettingsBackupFormatException) {
            assertTrue(ex.newerVersion)
        }
    }

    @Test
    fun `import refuses a file that is not an export`() =
        runBlocking {
            val context = RuntimeEnvironment.getApplication() as Context
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val prefsStore = newPreferencesStore(scope, "reject_prefs.pb")
            val keyStore = newKeyValueStore(scope, "reject_keys.preferences_pb")
            val db = newDb(context)
            try {
                val service = newService(context, prefsStore, keyStore, db, FakeMostRecentServerProvider())
                val result = service.importJson("{}")
                assertTrue(result is ImportResult.Error)
                assertEquals(
                    ImportError.INVALID_FILE,
                    (result as ImportResult.Error).kind,
                )
            } finally {
                db.close()
                scope.cancel()
            }
        }

    @Test
    fun `export from one box restores settings, logins and active profile on a fresh box`() =
        runBlocking {
            val context = RuntimeEnvironment.getApplication() as Context
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                // Source box: populate every store from sample data.
                val sourcePrefs = newPreferencesStore(scope, "source_prefs.pb")
                val sourceKeys = newKeyValueStore(scope, "source_keys.preferences_pb")
                val sourceDb = newDb(context)
                val sourceProvider = FakeMostRecentServerProvider()
                val sample = sampleBackup()
                val sourceService =
                    newService(context, sourcePrefs, sourceKeys, sourceDb, sourceProvider)

                sourcePrefs.updateData { appPrefs() }
                sourceKeys.edit { prefs ->
                    sample.keyValues.forEach { (key, value) ->
                        prefs[stringPreferencesKey(key)] = value
                    }
                }
                sourceDb.serverDao().addOrUpdateServer(sample.servers.first())
                val mainUser = sourceDb.serverDao().addOrUpdateUser(sample.users[0].copy(rowId = 0))
                val kidUser = sourceDb.serverDao().addOrUpdateUser(sample.users[1].copy(rowId = 0))
                sourceDb.seerrServerDao().addOrUpdateServer(sample.seerrServers.first())
                val seerrServer = sourceDb.seerrServerDao().getServer(sample.seerrServers.first().url)!!
                sourceDb.seerrServerDao().addUser(
                    sample.seerrUsers.first().copy(
                        jellyfinUserRowId = mainUser.rowId,
                        serverId = seerrServer.server.id,
                    ),
                )
                sourceDb.serverPreferencesDao().saveNavDrawerPinnedItems(
                    NavDrawerPinnedItem(mainUser.rowId, "lib-1", NavPinType.PINNED, 0),
                )
                sourceDb.libraryDisplayInfoDao().saveItem(
                    LibraryDisplayInfo(
                        userId = mainUser.rowId,
                        itemId = "lib-1",
                        sort = ItemSortBy.SORT_NAME,
                        direction = SortOrder.ASCENDING,
                        filter = com.github.damontecres.wholphin.data.model.GetItemsFilter(),
                        viewOptions = null,
                    ),
                )
                sourceDb.rememberedTabDao().save(
                    RememberedTab(mainUser.rowId, "series-1", 2),
                )
                sourceDb.seriesTrackChoiceDao().save(
                    SeriesTrackChoice(
                        userId = mainUser.rowId,
                        parentId = seriesId,
                        type = SeriesTrackChoiceType.SUBTITLE,
                        parentType = TrackChoiceParentType.SERIES,
                        language = "eng",
                    ),
                )
                sourceDb.playbackLanguageChoiceDao().save(
                    PlaybackLanguageChoice(
                        userId = mainUser.rowId,
                        seriesId = seriesId,
                        audioLanguage = "eng",
                    ),
                )
                sourceProvider.save(CurrentUser(sample.servers.first(), mainUser))
                val homeDir = File(context.filesDir, "home_settings")
                homeDir.mkdirs()
                File(homeDir, "home_settings_${mainUser.id}.json").writeText("""{"version":2,"rows":[]}""")

                val exported = SettingsBackupCodec.encode(sourceService.buildBackup())
                assertEquals(2, SettingsBackupCodec.decode(exported).users.size)
                sourceDb.close()

                // New box: fresh stores, fresh database, no active session.
                homeDir.deleteRecursively()
                val destPrefs = newPreferencesStore(scope, "dest_prefs.pb")
                val destKeys = newKeyValueStore(scope, "dest_keys.preferences_pb")
                val destDb = newDb(context)
                val destProvider = FakeMostRecentServerProvider()
                try {
                    val destService =
                        newService(context, destPrefs, destKeys, destDb, destProvider)
                    val result = destService.importJson(exported)
                    assertTrue("expected success but was $result", result is ImportResult.Success)
                    assertEquals(BackupSummary(2, 1, 1), (result as ImportResult.Success).summary)

                    // Device preferences, including theme, look and TMDB key.
                    val restoredPrefs = destPrefs.data.first()
                    assertEquals(appPrefs().interfacePreferences, restoredPrefs.interfacePreferences)
                    assertEquals(appPrefs().playbackPreferences, restoredPrefs.playbackPreferences)

                    // Per-profile key-value store, e.g. AccountPreferences (glass, TMDB key, Seerr).
                    val restoredKeys = destKeys.data.first()
                    assertEquals(
                        sample.keyValues.values.first(),
                        restoredKeys[stringPreferencesKey(sample.keyValues.keys.first())],
                    )

                    // Jellyfin server and both saved logins.
                    val restoredServer = destDb.serverDao().getServer(serverId)!!
                    assertEquals(sample.servers.first().url, restoredServer.server.url)
                    assertEquals(2, restoredServer.users.size)
                    val restoredMain = restoredServer.users.first { it.id == mainUserId }
                    val restoredKid = restoredServer.users.first { it.id == kidUserId }
                    assertEquals("token-main", restoredMain.accessToken)
                    assertEquals("token-kid", restoredKid.accessToken)
                    assertEquals("1234", restoredKid.pin)

                    // Seerr server address and login, keyed to the restored profile row.
                    val seerrServers = destDb.seerrServerDao().getServers()
                    assertEquals(1, seerrServers.size)
                    assertEquals("http://192.168.1.50:5055", seerrServers.first().server.url)
                    assertEquals(1, seerrServers.first().users.size)
                    val restoredSeerrUser = seerrServers.first().users.first()
                    assertEquals(restoredMain.rowId, restoredSeerrUser.jellyfinUserRowId)
                    assertEquals("john", restoredSeerrUser.username)
                    assertEquals("secret-password", restoredSeerrUser.password)

                    // Local home rows file.
                    val restoredHome = File(File(context.filesDir, "home_settings"), "home_settings_$mainUserId.json")
                    assertTrue(restoredHome.exists())
                    assertEquals("""{"version":2,"rows":[]}""", restoredHome.readText())

                    // Layout and per-profile track rows follow the restored profile row.
                    assertEquals(
                        "lib-1",
                        destDb.serverPreferencesDao().getNavDrawerPinnedItems(restoredMain.rowId).single().itemId,
                    )
                    assertEquals(
                        1,
                        destDb.libraryDisplayInfoDao().getItems(restoredMain.rowId).size,
                    )
                    assertEquals(
                        "series-1",
                        destDb.rememberedTabDao().getItems(restoredMain.rowId).single().itemId,
                    )
                    assertEquals(
                        1,
                        destDb.seriesTrackChoiceDao().getAll(restoredMain.rowId).size,
                    )

                    // Active profile comes back without a new login.
                    val active = destProvider.current
                    assertTrue(active is MostRecentServer.ServerAndUser)
                    active as MostRecentServer.ServerAndUser
                    assertEquals(serverId, active.serverId)
                    assertEquals(mainUserId, active.userId)
                    assertEquals("token-main", active.accessToken)
                    assertNotNull(destProvider.saved)
                } finally {
                    destDb.close()
                }
            } finally {
                scope.cancel()
            }
        }

    private fun newDb(context: Context): AppDatabase =
        Room
            .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun newPreferencesStore(
        scope: CoroutineScope,
        name: String,
    ): DataStore<AppPreferences> =
        DataStoreFactory.create(
            serializer = AppPreferencesSerializer(),
            scope = scope,
            produceFile = { File(temporaryFolder.root, name) },
        )

    private fun newKeyValueStore(
        scope: CoroutineScope,
        name: String,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(temporaryFolder.root, name) },
        )

    private fun newService(
        context: Context,
        prefs: DataStore<AppPreferences>,
        keys: DataStore<Preferences>,
        db: AppDatabase,
        provider: MostRecentServerProvider,
    ): SettingsBackupService =
        SettingsBackupService(
            context = context,
            preferencesDataStore = prefs,
            keyValueDataStore = keys,
            serverDao = db.serverDao(),
            serverPreferencesDao = db.serverPreferencesDao(),
            libraryDisplayInfoDao = db.libraryDisplayInfoDao(),
            rememberedTabDao = db.rememberedTabDao(),
            seriesTrackChoiceDao = db.seriesTrackChoiceDao(),
            playbackLanguageChoiceDao = db.playbackLanguageChoiceDao(),
            seerrServerDao = db.seerrServerDao(),
            mostRecentServerProvider = provider,
        )
}
