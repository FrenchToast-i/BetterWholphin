package com.github.damontecres.wholphin.services.pbs

import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

private class Cached<T>(
    val value: T,
    val at: Long,
)

/**
 * The PBS KIDS catalog and its stream resolver, as the Kids page reads them.
 *
 * Nothing is authenticated and nothing is stored: the site publishes its catalog to anyone who
 * asks, and each stream list is resolved to a fresh media address at the moment a title is opened,
 * because the addresses rotate. Every call here is a single read of that public API, made straight
 * from the device to PBS; a failure is reported as no catalog rather than retried in the
 * background.
 *
 * The page has to open in a few seconds on a television, so the work is bounded: show artwork is
 * fetched in parallel, only the first page of a show's videos is read, and only the first few
 * titles are proved playable. The answers are kept in memory for a short time so returning to
 * the page is instant.
 */
@Singleton
class PbsKidsService
    @Inject
    constructor(
        @param:StandardOkHttpClient private val client: OkHttpClient,
    ) {
        private val json =
            Json {
                ignoreUnknownKeys = true
                explicitNulls = false
                coerceInputValues = true
            }

        private val showCache = AtomicReference<Cached<List<PbsShow>>?>(null)
        private val videoCache = ConcurrentHashMap<String, Cached<List<PbsVideo>>>()
        private val imageCache = ConcurrentHashMap<String, PbsShow>()
        private val stateLock = Mutex()
        private val inFlight = mutableSetOf<String>()

        /** One shared ceiling on resolver calls across every show loading at the same time. */
        private val verifyGate = Semaphore(VERIFY_PARALLEL)

        /**
         * The shows on the site, with their own artwork.
         *
         * The list is one query and returns immediately; a show's artwork is asked for per show
         * by [showWithImage] while its videos load, so the page never waits for every show's
         * picture before it can draw.
         */
        suspend fun shows(): List<PbsShow> =
            withContext(WholphinDispatchers.IO) {
                val now = System.currentTimeMillis()
                showCache.get()?.takeIf { now - it.at < CACHE_TTL_MS }?.let { return@withContext it.value }
                val data =
                    query(PbsCatalog.queryShows).data
                        ?: return@withContext emptyList()
                val shows =
                    data["pbsKidsShows"]
                        ?.jsonArray
                        ?.mapNotNull { element ->
                            val show = element.jsonObject
                            val slug = show.string("slug") ?: return@mapNotNull null
                            val title = show.string("title") ?: return@mapNotNull null
                            if (slug == CATALOG_NAMESPACE) return@mapNotNull null
                            PbsShow(slug = slug, title = title)
                        }.orEmpty()
                showCache.set(Cached(shows, now))
                shows
            }

        /** One show plus its artwork, fetched once and kept for the app session. */
        suspend fun showWithImage(show: PbsShow): PbsShow =
            withContext(WholphinDispatchers.IO) {
                imageCache[show.slug]?.let { return@withContext it }
                val result = showImage(show)
                if (result.characterImage != null || result.squareImage != null) {
                    imageCache[show.slug] = result
                }
                result
            }

        /** One show's public videos, newest first, from the first page of the catalog. */
        suspend fun videos(slug: String): List<PbsVideo> =
            withContext(WholphinDispatchers.IO) {
                val now = System.currentTimeMillis()
                videoCache[slug]?.takeIf { now - it.at < CACHE_TTL_MS }?.let { return@withContext it.value }
                val data = query(PbsCatalog.queryVideos(slug, FIRST_PAGE)).data ?: return@withContext emptyList()
                val items =
                    data["mediaManagerVideoSearch"]
                        ?.jsonArray
                        ?.mapNotNull { element ->
                            runCatching { json.decodeFromJsonElement<PbsVideo>(element) }.getOrNull()
                        }.orEmpty()
                        .distinctBy { it.id }
                videoCache[slug] = Cached(items, now)
                items
            }

        /**
         * The videos that play right now.
         *
         * PBS lists titles it will not stream — a retired show, a list that has aged out — and a
         * tile the viewer presses that only toasts "cannot play" is worse than no tile. Each
         * video's first list is asked once; [maxVerify] bounds how many new titles one call may
         * check so a page never waits for a show's whole catalog before it can draw. The answers
         * are kept for the app's life, so later visits fill in the rest without repeating work.
         * A timeout is not cached: only a title PBS definitively refused (or proved playable) is
         * remembered, so a slow answer is retried on the next visit instead of hiding a title.
         */
        suspend fun playable(
            videos: List<PbsVideo>,
            maxVerify: Int = Int.MAX_VALUE,
        ): List<PbsVideo> =
            withContext(WholphinDispatchers.IO) {
                val toVerify =
                    stateLock.withLock {
                        val alreadyChecked = checked.value
                        val alreadyPlayable = playableIds.value
                        buildList {
                            if (maxVerify > 0) {
                                for (video in videos) {
                                    if (
                                        video.id !in alreadyChecked &&
                                        video.id !in alreadyPlayable &&
                                        video.id !in inFlight
                                    ) {
                                        if (size >= maxVerify) break
                                        add(video)
                                    }
                                }
                            }
                        }.also { list -> inFlight += list.map { it.id } }
                    }
                if (toVerify.isNotEmpty()) {
                    try {
                        verify(toVerify)
                    } finally {
                        stateLock.withLock { inFlight -= toVerify.map { it.id }.toSet() }
                    }
                }
                // A title another call is still proving is not a refusal: wait for that call
                // instead of dropping it, or a show page opened while the shelf is loading draws
                // an empty grid for titles that are about to be proved playable.
                while (true) {
                    val waiting = stateLock.withLock { videos.any { it.id in inFlight } }
                    if (!waiting) break
                    delay(25)
                }
                val playable = playableIds.value
                videos.filter { video -> video.id in playable }
            }

        private suspend fun verify(videos: List<PbsVideo>) {
            // PBS answers a dozen readers without trouble, and the page waits for the answer, so
            // the check runs wide. The gate is shared across shows so the total stays bounded.
            coroutineScope {
                videos
                    .map { video ->
                        async {
                            verifyGate.withPermit {
                                val lists = PbsCatalog.checks(video)
                                if (lists.isEmpty()) {
                                    checked.update { it + video.id }
                                    return@withPermit
                                }
                                var uncertain = false
                                for (list in lists) {
                                    try {
                                        // The first list that resolves proves the video; the rest
                                        // are asked only when one refuses.
                                        if (resolves(list.url)) {
                                            playableIds.update { it + video.id }
                                            return@withPermit
                                        }
                                    } catch (e: Exception) {
                                        if (e is CancellationException) throw e
                                        // A timeout or broken connection is not a refusal: leave
                                        // the title unchecked so a later visit can try again.
                                        uncertain = true
                                        Timber.d("PBS check failed for %s: %s", video.id, e.javaClass.simpleName)
                                        break
                                    }
                                }
                                if (!uncertain) {
                                    // Every list answered and none resolved: a definitive refusal.
                                    checked.update { it + video.id }
                                }
                            }
                        }
                    }.awaitAll()
            }
        }

        /**
         * Whether PBS resolves one stream list, asked as a question.
         *
         * The resolver answers with an error body for a list it will not serve, so a refused list
         * is `false` rather than an exception. Only a broken connection throws.
         */
        private fun resolves(listUrl: String): Boolean {
            val request = Request.Builder().url(listUrl + PbsCatalog.RESOLVE_SUFFIX).get().build()
            executeWithTimeout(request, CHECK_TIMEOUT_SECONDS).use { response ->
                if (!response.isSuccessful) return false
                val body = response.body.string()
                val answer =
                    runCatching { json.decodeFromString<PbsResolved>(body) }.getOrNull()
                return PbsCatalog.playableAddress(answer) != null
            }
        }

        /**
         * A playable address for a video, or the first stream list that could not be resolved.
         *
         * The lists are tried in [PbsCatalog.streamLists]' order and the first one PBS resolves to
         * a media address wins; a list that refuses is the whole attempt's failure.
         */
        suspend fun resolve(video: PbsVideo): Result<String> =
            withContext(WholphinDispatchers.IO) {
                val lists = PbsCatalog.streamLists(video)
                if (lists.isEmpty()) return@withContext Result.failure(NoPbsSource)
                var last: Throwable = NoPbsSource
                for (list in lists) {
                    try {
                        val answer = resolveList(list.url)
                        val address = PbsCatalog.playableAddress(answer)
                        if (address != null) return@withContext Result.success(address)
                        last = PbsUnresolved(list.profile)
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        // A playlist that cannot be read is this list's failure; the next profile
                        // may still play.
                        Timber.w("PBS stream list %s failed: %s", list.profile, e.javaClass.simpleName)
                        last = e
                    }
                }
                Result.failure(last)
            }

        private val checked = MutableStateFlow<Set<String>>(emptySet())
        private val playableIds = MutableStateFlow<Set<String>>(emptySet())

        private fun resolveList(listUrl: String): PbsResolved {
            val request = Request.Builder().url(listUrl + PbsCatalog.RESOLVE_SUFFIX).get().build()
            executeWithTimeout(request, RESOLVE_TIMEOUT_SECONDS).use { response ->
                if (!response.isSuccessful) return PbsResolved(status = "HTTP ${response.code}")
                val body = response.body.string()
                return runCatching { json.decodeFromString<PbsResolved>(body) }
                    .getOrElse { PbsResolved(status = "unreadable") }
            }
        }

        private fun showImage(show: PbsShow): PbsShow =
            try {
                val answer = query(PbsCatalog.queryShowImage(show.slug)).data?.get("pbsKidsShow")?.jsonObject
                if (answer == null) {
                    show
                } else {
                    show.copy(
                        characterImage = answer.assetUrl("showCircleImageTransparent"),
                        squareImage = answer.assetUrl("showSquareImage"),
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.d("No PBS artwork for %s: %s", show.slug, e.javaClass.simpleName)
                show
            }

        /** The first asset of a show's image list, which is the one the site draws. */
        private fun JsonObject.assetUrl(key: String): String? =
            this[key]?.jsonArray?.firstOrNull()?.jsonObject?.string("url")

        private fun executeWithTimeout(
            request: Request,
            seconds: Long,
        ): Response {
            val call = client.newCall(request)
            call.timeout().timeout(seconds, TimeUnit.SECONDS)
            return call.execute()
        }

        private fun query(query: String): GraphAnswer {
            val request =
                Request
                    .Builder()
                    .url(PbsCatalog.GRAPHQL_URL)
                    // The site only answers its own pages' requests.
                    .header("Origin", PbsCatalog.SITE_ORIGIN)
                    .header("Referer", "${PbsCatalog.SITE_ORIGIN}/")
                    .post(JsonObject(mapOf("query" to JsonPrimitive(query))).toString().toRequestBody(JSON))
                    .build()
            executeWithTimeout(request, QUERY_TIMEOUT_SECONDS).use { response ->
                if (!response.isSuccessful) {
                    throw java.io.IOException("PBS catalog answered HTTP ${response.code}")
                }
                val body = response.body.string()
                val parsed = json.parseToJsonElement(body).jsonObject
                val data = parsed["data"] as? JsonObject
                if (data == null) {
                    val message = parsed["errors"]?.jsonArray?.firstOrNull()?.jsonObject?.string("message")
                    throw java.io.IOException(message ?: "PBS catalog returned no data")
                }
                return GraphAnswer(data)
            }
        }

        private fun JsonObject.string(key: String): String? =
            this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

        private companion object {
            val JSON = "application/json".toMediaType()

            const val VERIFY_PARALLEL = 16
            const val FIRST_PAGE = 1

            /** Cached catalogs stay useful for ten minutes; streams themselves are resolved fresh. */
            const val CACHE_TTL_MS = 10 * 60 * 1000L

            /** Per-call ceilings so one unresponsive PBS host cannot hold the page for long. */
            const val QUERY_TIMEOUT_SECONDS = 8L
            const val CHECK_TIMEOUT_SECONDS = 4L
            const val RESOLVE_TIMEOUT_SECONDS = 8L

            /** The catalog namespace itself, which lists as a "show" but has no videos. */
            const val CATALOG_NAMESPACE = "pbs-kids"
        }

        private class GraphAnswer(val data: JsonObject?)
    }

/** A title with no public stream at all. */
data object NoPbsSource : Exception("This title has no public stream")

/** Every stream list the catalog offered was refused by the resolver. */
class PbsUnresolved(
    val profile: String,
) : Exception("PBS did not resolve the $profile stream")
