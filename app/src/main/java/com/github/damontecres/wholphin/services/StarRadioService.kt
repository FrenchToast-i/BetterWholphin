package com.github.damontecres.wholphin.services

import android.os.SystemClock
import com.github.damontecres.wholphin.services.hilt.DefaultCoroutineScope
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Polls Star 102.5's now-playing feed while at least one station surface is visible.
 *
 * Consumers acquire and release (the station page, the Music entry card and Now Playing while
 * the station is playing), so leaving a screen cancels the poll job and the endpoint is not
 * hammered in the background. The interval is adaptive ([StarRadioPoll]): slow while the
 * current item has time left, fast near its listed end and during jingles so a short jingle is
 * seen, then slow again. A failed fetch marks the station unreachable and retries on the slow
 * interval.
 *
 * Only the now-playing feed is requested here. A track change updates the shared state and
 * never touches the media player, so the audio stream keeps playing through it.
 */
@Singleton
class StarRadioService
    @Inject
    constructor(
        @param:StandardOkHttpClient private val client: OkHttpClient,
        @param:DefaultCoroutineScope private val defaultScope: CoroutineScope,
    ) {
        private val _state = MutableStateFlow(StarRadioState())
        val state: StateFlow<StarRadioState> = _state

        private val lock = Any()
        private var consumers = 0
        private var pollJob: Job? = null
        private var baseUrl: String = StarRadioConfig.DEFAULT_BASE_URL

        fun acquire(url: String = StarRadioConfig.DEFAULT_BASE_URL) {
            synchronized(lock) {
                consumers += 1
                baseUrl = StarRadioConfig.normalizedBaseUrl(url)
                if (pollJob?.isActive != true) {
                    pollJob =
                        defaultScope.launch {
                            var lastTrackKey: String? = null
                            var fastPollsWithoutChange = 0
                            while (isActive) {
                                fetchOnce(baseUrl)
                                val snapshot = _state.value
                                val trackKey = snapshot.nowPlaying?.trackKey
                                fastPollsWithoutChange =
                                    when {
                                        trackKey == null || trackKey != lastTrackKey -> 0
                                        StarRadioPoll.isFastPhase(snapshot) -> fastPollsWithoutChange + 1
                                        else -> 0
                                    }
                                lastTrackKey = trackKey
                                delay(StarRadioPoll.nextDelayMs(snapshot, fastPollsWithoutChange))
                            }
                        }
                }
            }
        }

        fun release() {
            synchronized(lock) {
                consumers = (consumers - 1).coerceAtLeast(0)
                if (consumers == 0) {
                    pollJob?.cancel()
                    pollJob = null
                }
            }
        }

        suspend fun fetchOnce(url: String = baseUrl): StarNowPlaying? =
            withContext(WholphinDispatchers.IO) {
                try {
                    val request =
                        Request
                            .Builder()
                            .url(StarRadioConfig.nowPlayingUrl(url))
                            .header("Cache-Control", "no-cache")
                            .build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            markUnreachable()
                            return@use null
                        }
                        val body = response.body?.string().orEmpty()
                        val parsed = StarNowPlayingParser.parse(body)
                        if (parsed == null) {
                            markUnreachable()
                            null
                        } else {
                            _state.value =
                                StarRadioState(
                                    nowPlaying = parsed,
                                    fetchedAtMs = SystemClock.elapsedRealtime(),
                                    reachable = true,
                                )
                            parsed
                        }
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w("Star radio now-playing unavailable: %s", ex.javaClass.simpleName)
                    markUnreachable()
                    null
                }
            }

        private fun markUnreachable() {
            _state.update { it.copy(reachable = false) }
        }
    }
