package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Picks the best stream for a title from the personal stream server's answer.
 *
 * The server lists sources in its own discovery order, which is not quality order: the same
 * title can answer with a 4K copy beside a phone camera recording of a laptop, and the first
 * entry is not reliably the best one. This service turns each answer into [StreamCandidate]s,
 * probes the HLS master playlists that matter for real resolution and bitrate, scores them with
 * [StreamRanker], and keeps the order stable per title.
 *
 * It also learns per profile, like the discovery watchlist: a stream the viewer picked from the
 * debug list moves to the front for that title next time; a source that failed to play is
 * demoted; one that actually played gets a smaller positive nudge.
 */
@Singleton
class StreamPicker
    @Inject
    constructor(
        @param:StandardOkHttpClient private val client: OkHttpClient,
        private val keyValueService: KeyValueService,
        private val serverRepository: ServerRepository,
        @param:IoCoroutineScope private val scope: CoroutineScope,
    ) {
        private data class CachedRanking(
            val sources: List<StreamResult.Playable.Source>,
            val createdAtMs: Long,
        )

        private val cache = mutableMapOf<String, CachedRanking>()
        private val mutex = Mutex()

        /**
         * Rank [sources] for [item]. The returned list keeps every usable candidate best first;
         * rejected sources (wrong title, wrong episode, trailers, news clips) are removed.
         */
        suspend fun rank(
            item: TmdbItem,
            sources: List<StreamResult.Playable.Source>,
        ): List<StreamResult.Playable.Source> {
            val titleKey = streamTitleKey(item)
            cache[titleKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.createdAtMs < CACHE_TTL_MS) {
                    return cached.sources
                }
            }
            val context =
                StreamTitleContext(
                    title = item.displayTitle,
                    year = item.displayYear,
                    season = item.season,
                    episode = item.episode,
                )
            val history = readHistory()
            val candidates =
                sources.mapIndexed { index, source -> candidateFrom(index, source, context) }
            val picked = StreamRanker.pick(candidates, context, history, titleKey)
            val probeTargets =
                picked
                    .filter { it.candidate.protocol == "hls" || it.candidate.url.contains(".m3u8", true) }
                    .take(MAX_PROBES)
            val probes = probeAll(probeTargets.map { it.candidate.url })
            val probedCandidates =
                candidates.map { candidate ->
                    val probe = probes[candidate.url] ?: return@map candidate
                    applyProbe(candidate, probe)
                }
            val finalRanked = StreamRanker.pick(probedCandidates, context, history, titleKey)
            val ranked =
                finalRanked.mapIndexed { index, rankedStream ->
                    val candidate = rankedStream.candidate
                    StreamResult.Playable.Source(
                        url = candidate.url,
                        headers = sources.getOrNull(candidate.index)?.headers.orEmpty(),
                        provider = candidate.provider,
                        providerName = candidate.providerName,
                        protocol = candidate.protocol,
                        declaredQuality = candidate.declaredQuality,
                        upstreamUrl = candidate.upstreamUrl,
                        upstreamHost = candidate.host.takeIf { it.isNotBlank() },
                        sourceKey = candidate.sourceKey,
                        label = StreamRanker.describe(candidate),
                        codename = STREAM_CODENAMES.getOrElse(index) { "" },
                        score = rankedStream.score,
                    )
                }
            if (ranked.isNotEmpty()) {
                cache[titleKey] = CachedRanking(ranked, System.currentTimeMillis())
            }
            return ranked
        }

        /** Remember that the viewer picked this source for this title. */
        fun recordChoice(
            titleKey: String,
            sourceKey: String,
        ) {
            if (titleKey.isBlank() || sourceKey.isBlank()) return
            updateHistory(titleKey) { history ->
                val providerKey = sourceKey.substringBefore('|').ifBlank { sourceKey }
                val records =
                    upsertRecord(history.records, providerKey, titleKey) {
                        it.copy(chosen = it.chosen + 1, updatedAtMs = System.currentTimeMillis())
                    }
                history.copy(
                    titleChoice = history.titleChoice + (titleKey to providerKey),
                    records = records,
                )
            }
        }

        /** Remember that this source played for the viewer. */
        fun recordPlayed(
            titleKey: String,
            sourceKey: String,
        ) {
            if (sourceKey.isBlank()) return
            updateHistory(titleKey) { history ->
                val providerKey = sourceKey.substringBefore('|').ifBlank { sourceKey }
                val records =
                    upsertRecord(history.records, providerKey, "") {
                        it.copy(played = it.played + 1, updatedAtMs = System.currentTimeMillis())
                    }.let { global ->
                        if (titleKey.isBlank()) {
                            global
                        } else {
                            upsertRecord(global, providerKey, titleKey) {
                                it.copy(played = it.played + 1, updatedAtMs = System.currentTimeMillis())
                            }
                        }
                    }
                history.copy(records = records)
            }
        }

        /** Remember that this source failed to open or broke during playback. */
        fun recordFailure(
            titleKey: String,
            sourceKey: String,
        ) {
            if (sourceKey.isBlank()) return
            updateHistory(titleKey) { history ->
                val providerKey = sourceKey.substringBefore('|').ifBlank { sourceKey }
                val records =
                    upsertRecord(history.records, providerKey, "") {
                        it.copy(failed = it.failed + 1, updatedAtMs = System.currentTimeMillis())
                    }.let { global ->
                        if (titleKey.isBlank()) {
                            global
                        } else {
                            upsertRecord(global, providerKey, titleKey) {
                                it.copy(failed = it.failed + 1, updatedAtMs = System.currentTimeMillis())
                            }
                        }
                    }
                val titleChoice =
                    if (titleKey.isNotBlank() && history.titleChoice[titleKey] == providerKey) {
                        history.titleChoice - titleKey
                    } else {
                        history.titleChoice
                    }
                history.copy(titleChoice = titleChoice, records = records)
            }
        }

        private fun updateHistory(
            titleKey: String,
            transform: (StreamHistory) -> StreamHistory,
        ) {
            cache.remove(titleKey)
            scope.launch {
                try {
                    mutex.withLock {
                        val userId = serverRepository.currentUser?.id
                        val current =
                            if (userId == null) {
                                StreamHistory()
                            } else {
                                keyValueService.get(userId, KEY, StreamHistory()).first()
                            }
                        val updated = transform(current)
                        if (userId != null) {
                            keyValueService.save(userId, KEY, updated)
                        }
                    }
                } catch (ex: Exception) {
                    if (ex is CancellationException) throw ex
                    Timber.w("Could not save stream history: %s", ex.javaClass.simpleName)
                }
            }
        }

        private suspend fun readHistory(): StreamHistory =
            try {
                val userId = serverRepository.currentUser?.id ?: return StreamHistory()
                withTimeoutOrNull(500) {
                    keyValueService.get(userId, KEY, StreamHistory()).first()
                } ?: StreamHistory()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.v("Could not read stream history: %s", ex.javaClass.simpleName)
                StreamHistory()
            }

        private fun upsertRecord(
            records: List<StreamPickRecord>,
            sourceKey: String,
            titleKey: String,
            transform: (StreamPickRecord) -> StreamPickRecord,
        ): List<StreamPickRecord> {
            val existing =
                records.firstOrNull { it.sourceKey == sourceKey && it.titleKey == titleKey }
                    ?: StreamPickRecord(sourceKey = sourceKey, titleKey = titleKey)
            val updated = transform(existing)
            return records.filterNot {
                it.sourceKey == sourceKey && it.titleKey == titleKey
            } + updated
        }

        private fun candidateFrom(
            index: Int,
            source: StreamResult.Playable.Source,
            context: StreamTitleContext,
        ): StreamCandidate {
            val upstream = source.upstreamUrl.orEmpty()
            val host =
                source.upstreamHost?.takeIf { it.isNotBlank() }
                    ?: runCatching { URI(upstream).host }.getOrNull().orEmpty()
            val providerPart =
                source.provider?.takeIf { it.isNotBlank() }
                    ?: source.providerName?.takeIf { it.isNotBlank() }
                    ?: host.ifBlank { "source$index" }
            val sourceKey =
                source.sourceKey.ifBlank { "$providerPart|$host" }
            val path = runCatching { URI(upstream).path }.getOrNull().orEmpty()
            val decodedPath = runCatching { URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
            val text = decodedPath.ifBlank { upstream.substringBefore('?') }
            val episodeCode = parseEpisodeCode(text)
            val years = parseYears(text)
            val episodeMatches =
                if (episodeCode != null && context.season != null && context.episode != null) {
                    episodeCode.first == context.season && episodeCode.second == context.episode
                } else {
                    null
                }
            val yearMatches =
                if (years.isNotEmpty() && context.year != null && context.season == null) {
                    years.any { kotlin.math.abs(it.toInt() - context.year.toInt()) <= 1 }
                } else {
                    null
                }
            val titleMatches = if (pathMatchesTitle(text, context.title)) true else null
            val declared = source.declaredQuality?.takeIf { it.isNotBlank() }
            val sourceType = parseSourceType("$text ${declared.orEmpty()} ${source.releaseGroup.orEmpty()}")
            val releaseGroup = source.releaseGroup?.takeIf { it.isNotBlank() } ?: parseReleaseGroup(text)
            return StreamCandidate(
                index = index,
                url = source.url,
                sourceKey = sourceKey,
                upstreamUrl = upstream,
                provider = source.provider,
                providerName = source.providerName,
                protocol = source.protocol,
                declaredQuality = declared,
                width = source.width ?: qualityWidth(declared),
                height = source.height,
                bitrateBps = source.bitrateBps,
                audioLanguages = source.audioLanguages,
                sourceType = sourceType,
                releaseGroup = releaseGroup,
                fileSizeBytes = source.fileSizeBytes,
                durationMinutes = source.durationMinutes,
                seeders = source.seeders,
                health = source.health,
                titleMatches = titleMatches,
                yearMatches = yearMatches,
                episodeMatches = episodeMatches,
                imdbId = parseImdbId(text),
                isJunk = looksLikeJunk(text),
                isCameraRecording = sourceType == SourceType.CAM || sourceType == SourceType.TELESYNC,
            )
        }

        private suspend fun probeAll(urls: List<String>): Map<String, ProbeOutcome> =
            coroutineScope {
                urls
                    .map { url ->
                        async(Dispatchers.IO) { url to probe(url) }
                    }.awaitAll()
                    .toMap()
            }

        private suspend fun probe(url: String): ProbeOutcome =
            withContext(Dispatchers.IO) {
                try {
                    val request = Request.Builder().url(url).build()
                    val call = client.newCall(request)
                    call.timeout().timeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    call.execute().use { response ->
                        if (!response.isSuccessful) return@withContext ProbeOutcome.Failed
                        val body = response.body?.string()
                        val probe = parseHlsMaster(body)
                        if (probe == null) ProbeOutcome.Failed else ProbeOutcome.Success(probe)
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.v("Stream probe failed: %s", ex.javaClass.simpleName)
                    ProbeOutcome.Failed
                }
            }

        private fun applyProbe(
            candidate: StreamCandidate,
            outcome: ProbeOutcome,
        ): StreamCandidate =
            when (outcome) {
                is ProbeOutcome.Failed -> candidate.copy(probeFailed = true, health = 0f)
                is ProbeOutcome.Success -> {
                    val probe = outcome.probe
                    val languages =
                        if (probe.audioLanguages.isNotEmpty()) {
                            candidate.audioLanguages + probe.audioLanguages
                        } else {
                            candidate.audioLanguages
                        }
                    candidate.copy(
                        width = probe.width ?: candidate.width,
                        height = probe.height ?: candidate.height,
                        bitrateBps = probe.bitrateBps ?: candidate.bitrateBps,
                        codecs = probe.codecs ?: candidate.codecs,
                        audioLanguages = languages,
                        health = 1f,
                    )
                }
            }

        private sealed interface ProbeOutcome {
            data class Success(
                val probe: HlsProbe,
            ) : ProbeOutcome

            data object Failed : ProbeOutcome
        }

        private companion object {
            const val KEY = "streamPickerHistory"
            const val CACHE_TTL_MS = 10 * 60 * 1000L
            const val PROBE_TIMEOUT_MS = 2_500L
            const val MAX_PROBES = 8
        }
    }
