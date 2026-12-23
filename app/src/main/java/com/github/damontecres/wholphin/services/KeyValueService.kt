package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gets/saves a serializable object by name
 */
@Singleton
class KeyValueService
    @Inject
    constructor(
        val dataStore: DataStore<Preferences>,
    ) {
        val json =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                encodeDefaults = false
            }

        inline fun <reified T> get(key: String): Flow<T?> =
            dataStore.data.map { preferences ->
                preferences[stringPreferencesKey(key)]?.let { raw ->
                    // A stored value written by an older version, or corrupted, must not crash
                    // every collector of this flow: treat it as absent instead.
                    runCatching { json.decodeFromString<T>(serializer<T>(), raw) }
                        .onFailure { Timber.w(it, "Could not decode stored value for key %s", key) }
                        .getOrNull()
                }
            }

        inline fun <reified T> get(
            key: String,
            defaultValue: T,
        ): Flow<T> =
            dataStore.data.map { preferences ->
                preferences[stringPreferencesKey(key)]?.let { raw ->
                    runCatching { json.decodeFromString<T>(serializer<T>(), raw) }
                        .onFailure { Timber.w(it, "Could not decode stored value for key %s", key) }
                        .getOrNull()
                } ?: defaultValue
            }

        inline fun <reified T> get(
            userId: UUID,
            key: String,
            defaultValue: T,
        ): Flow<T> =
            dataStore.data.map { preferences ->
                preferences[stringPreferencesKey("${userId}_$key")]?.let { raw ->
                    runCatching { json.decodeFromString<T>(serializer<T>(), raw) }
                        .onFailure { Timber.w(it, "Could not decode stored value for key %s", key) }
                        .getOrNull()
                } ?: defaultValue
            }

        suspend inline fun <reified T> save(
            key: String,
            value: T,
        ) {
            dataStore.updateData { preferences ->
                val valueStr = json.encodeToString(value)
                preferences.toMutablePreferences().apply {
                    set(stringPreferencesKey(key), valueStr)
                }
            }
        }

        suspend inline fun <reified T> save(
            userId: UUID,
            key: String,
            value: T,
        ) {
            dataStore.updateData { preferences ->
                val valueStr = json.encodeToString(value)
                preferences.toMutablePreferences().apply {
                    set(stringPreferencesKey("${userId}_$key"), valueStr)
                }
            }
        }
    }
