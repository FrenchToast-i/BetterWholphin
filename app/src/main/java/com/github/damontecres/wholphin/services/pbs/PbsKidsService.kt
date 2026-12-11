package com.github.damontecres.wholphin.services.pbs

import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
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
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The PBS KIDS catalog and its stream resolver, as the Kids page reads them.
 *
 * Nothing is authenticated and nothing is stored: the site publishes its catalog to anyone who
 * asks, and each stream list is resolved to a fresh media address at the moment a title is opened,
 * because the addresses rotate. Every call here is a single read of that public API, made straight
 * from the device to PBS; a failure is reported as no catalog rather than retried in the
 * background.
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

        /**
         * The shows on the site, with their own artwork.
         *
         * The artwork is fetched from the same public catalog, one small query per show, so a
         * failure for one show leaves it without its cut-out rather than taking the list down.
         */
        suspend fun shows(): List<PbsShow> =
            withContext(WholphinDispatchers.IO) {
                val data =
                    query(PbsCatalog.queryShows).data
                        ?: return@withContext emptyList()
                data["pbsKidsShows"]
                    ?.jsonArray
                    ?.mapNotNull { element ->
                        val show = element.jsonObject
                        val slug = show.string("slug") ?: return@mapNotNull null
                        val title = show.string("title") ?: return@mapNotNull null
                        if (slug == CATALOG_NAMESPACE) return@mapNotNull null
                        PbsShow(slug = slug, title = title)
                    }.orEmpty()
                    .map { show -> showImage(show) }
            }

        /** One show's public videos, newest first, every page the catalog has. */
        suspend fun videos(slug: String): List<PbsVideo> =
            withContext(WholphinDispatchers.IO) {
                val result = mutableListOf<PbsVideo>()
                for (page in PbsCatalog.pages()) {
                    val data = query(PbsCatalog.queryVideos(slug, page)).data ?: break
                    val items =
                        data["mediaManagerVideoSearch"]
                            ?.jsonArray
                            ?.mapNotNull { element ->
                                runCatching { json.decodeFromJsonElement<PbsVideo>(element) }.getOrNull()
                            }.orEmpty()
                    result += items
                    if (items.size < PbsCatalog.pageSize()) break
                }
                result.distinctBy { it.id }
            }

        /**
         * The videos that play right now.
         *
         * PBS lists titles it will not stream — a retired show, a list that has aged out — and a
         * tile the viewer presses that only toasts "cannot play" is worse than no tile. Each
         * video's first list is asked once; the answers are kept for the app's life so returning
         * to a show costs nothing.
         */
        suspend fun playable(videos: List<PbsVideo>): List<PbsVideo> =
            withContext(WholphinDispatchers.IO) {
                val already = checked.value
                val unchecked = videos.filterNot { it.id in already }
                if (unchecked.isNotEmpty()) verify(unchecked)
                checked.update { it + videos.map { video -> video.id } }
                val playable = playableIds.value
                videos.filter { video -> video.id in playable }
            }

        private suspend fun verify(videos: List<PbsVideo>) {
            // PBS answers a dozen readers without trouble, and the page waits for the answer, so
            // the check runs wide: at four shows at a time the shelf took too long to fill.
            val gate = Semaphore(VERIFY_PARALLEL)
            coroutineScope {
                videos
                    .map { video ->
                        async {
                            gate.withPermit {
                                try {
                                    // The first list that resolves proves the video; the rest are
                                    // asked only when one refuses.
                                    if (PbsCatalog.checks(video).any { list -> resolves(list.url) }) {
                                        playableIds.update { it + video.id }
                                    }
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    Timber.d("PBS check failed for %s: %s", video.id, e.javaClass.simpleName)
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
            client.newCall(request).execute().use { response ->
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
            client.newCall(request).execute().use { response ->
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
            client.newCall(request).execute().use { response ->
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
