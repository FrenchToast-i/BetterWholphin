package com.github.damontecres.wholphin.services

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

/**
 * A stored JSON value written by an older version, or corrupted, must read as absent instead of
 * throwing out of the flow and crashing every screen that collects it.
 */
class KeyValueServiceTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder =
        TemporaryFolder
            .builder()
            .assureDeletion()
            .build()

    @Test
    fun `a corrupt stored value reads as null or the default`() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { File(temporaryFolder.root, "prefs.preferences_pb") },
                )
            try {
                val key = "broken"
                dataStore.edit { it[stringPreferencesKey(key)] = "{not valid json" }
                val service = KeyValueService(dataStore)
                assertNull(service.get<String>(key).first())
                assertEquals("fallback", service.get(key, "fallback").first())
                assertEquals(
                    "user fallback",
                    service.get(UUID.randomUUID(), key, "user fallback").first(),
                )
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun `a valid stored value still decodes`() =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { File(temporaryFolder.root, "valid.preferences_pb") },
                )
            try {
                val service = KeyValueService(dataStore)
                service.save("greeting", "hello")
                assertEquals("hello", service.get<String>("greeting").first())
            } finally {
                scope.cancel()
            }
        }
}
