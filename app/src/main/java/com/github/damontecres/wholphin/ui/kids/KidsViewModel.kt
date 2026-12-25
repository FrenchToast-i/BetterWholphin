package com.github.damontecres.wholphin.ui.kids

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.pbs.PbsKidsService
import com.github.damontecres.wholphin.services.pbs.PbsShow
import com.github.damontecres.wholphin.services.pbs.PbsVideo
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.LoadingState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber
import javax.inject.Inject

/**
 * PBS KIDS, read from PBS KIDS.
 *
 * The page is the site's own app: every show on it is one the site publishes, its videos are the
 * videos the site publishes for that show, and a video plays from the site's free stream. Nothing
 * here is the viewer's library, so the shelf is the same on every server; a title the library also
 * has still plays, because a video found in the library opens as the library's copy instead.
 */
@HiltViewModel
class KidsViewModel
    @Inject
    constructor(
        private val pbsService: PbsKidsService,
        private val player: KidsPlayer,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(KidsState())
        val state: StateFlow<KidsState> = _state.asStateFlow()

        private var started = false
        private var playJob: Job? = null

        /** The catalog, kept so a tap becomes the video it came from. */
        private var videos: List<PbsVideo> = emptyList()
        private var shows: List<PbsShow> = emptyList()

        /** The last full shelf, so a refresh streams new results over it instead of blanking it. */
        private var loaded: List<Pair<PbsShow, List<PbsVideo>>> = emptyList()

        fun init() {
            if (started) return
            started = true
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                _state.update { it.copy(loading = LoadingState.Loading) }
                try {
                    load()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Failed to load PBS KIDS")
                    _state.update { it.copy(loading = LoadingState.Error(ex.localizedMessage.orEmpty())) }
                }
            }
        }

        /**
         * The catalog, as it arrives.
         *
         * Each show's videos are fetched and then proved: a show joins the page as soon as its
         * videos are known to play, so the shelf fills in front of the viewer instead of holding
         * a spinner until the last show has answered. Results are placed by the site's own show
         * order, so the shelves do not reshuffle as slower shows come in. A show with nothing that
         * plays — or with no videos at all — is left out, because a tile that only says "cannot
         * play" is worse than no tile.
         */
        private suspend fun load() {
            val all = pbsService.shows()
            if (all.isEmpty()) {
                _state.value = KidsState(loading = LoadingState.Success)
                return
            }
            // The site's own show order is the shelf's order, so the viewer's first title is
            // among the first to answer.
            val results = arrayOfNulls<Pair<PbsShow, List<PbsVideo>>>(all.size)
            val previousBySlug = loaded.associateBy { it.first.slug }
            all.forEachIndexed { index, show ->
                previousBySlug[show.slug]?.let { results[index] = it }
            }
            val mutex = Mutex()
            coroutineScope {
                val gate = Semaphore(PROOF_PARALLEL)
                all.mapIndexed { index, show ->
                        async {
                            gate.withPermit {
                                try {
                                    // The show's artwork and its videos are asked for together,
                                    // so neither waits on the other before the shelf card is ready.
                                    val (withImage, playable) =
                                        coroutineScope {
                                            val image = async { pbsService.showWithImage(show) }
                                            val list =
                                                pbsService.playable(
                                                    pbsService.videos(show.slug),
                                                    SHELF_VERIFY,
                                                )
                                            image.await() to list
                                        }
                                    if (playable.isNotEmpty()) {
                                        mutex.withLock {
                                            results[index] = withImage to playable
                                            val playlists = results.filterNotNull()
                                            // Keep the tap targets in step with the shelf: cards drawn
                                            // while the rest of the catalog streams in must open and
                                            // play instead of doing nothing until the last show lands.
                                            shows = playlists.map { it.first }
                                            videos = playlists.flatMap { it.second }
                                            _state.value =
                                                KidsState(
                                                    loading = LoadingState.Loading,
                                                    shows =
                                                        playlists.map { (s, list) ->
                                                            KidsItems.show(s, list)
                                                        },
                                                    featured = featured(playlists),
                                                    watchNow = watchNow(playlists),
                                                )
                                        }
                                    }
                                } catch (ex: CancellationException) {
                                    throw ex
                                } catch (ex: Exception) {
                                    Timber.w(ex, "No PBS videos for %s", show.slug)
                                }
                            }
                        }
                    }
                    .awaitAll()
            }
            val playlists = results.filterNotNull()
            loaded = playlists
            shows = playlists.map { it.first }
            videos = playlists.flatMap { it.second }
            _state.value =
                KidsState(
                    loading = LoadingState.Success,
                    shows = playlists.map { (show, list) -> KidsItems.show(show, list) },
                    featured = featured(playlists),
                    watchNow = watchNow(playlists),
                )
        }

        private fun featured(playlists: List<Pair<PbsShow, List<PbsVideo>>>): List<BaseItem> =
            playlists
                .mapNotNull { (show, list) -> list.firstOrNull()?.let { show to it } }
                .take(HERO_COUNT)
                .map { (show, video) -> KidsItems.video(show, video) }

        private fun watchNow(playlists: List<Pair<PbsShow, List<PbsVideo>>>): List<BaseItem> {
            val seen = mutableSetOf<java.util.UUID>()
            return playlists
                .flatMap { (show, list) ->
                    list.drop(1)
                        .filter { seen.add(pbsItemId(it.id)) }
                        .take(RAIL_PER_SHOW)
                        .map { KidsItems.video(show, it) }
                }.take(WATCH_COUNT)
        }

        /** Open a show's own page. */
        fun openShow(slug: String) {
            val show = shows.firstOrNull { it.slug == slug } ?: return
            navigationManager.navigateTo(Destination.PbsShowPage(slug = show.slug, title = show.title))
        }

        /**
         * Play a video from the page.
         *
         * A video the library already has opens as its own library item, which is the better
         * picture and keeps resume and watched state. Anything else is resolved from PBS at this
         * moment and handed to the player as a stream, the same way a requested title is.
         */
        fun play(item: BaseItem) {
            val video = videos.firstOrNull { pbsItemId(it.id) == item.id } ?: return
            val show = shows.firstOrNull { it.slug == item.data.originalTitle } ?: showFor(video)
            if (playJob?.isActive == true) return
            playJob =
                viewModelScope.launchIO {
                    player.play(show?.title, show?.slug, video)
                }
        }

        private fun showFor(video: PbsVideo): PbsShow? =
            video.showSlug?.let { slug -> shows.firstOrNull { it.slug == slug } }

        private companion object {
            /** Shows proved at the same time; a few is fast and kind to PBS's catalog. */
            const val PROOF_PARALLEL = 8

            /** Newest titles proved per show on the shelf: the hero plus three rail cards. */
            const val SHELF_VERIFY = 5
            const val HERO_COUNT = 8
            const val RAIL_PER_SHOW = 3
            const val WATCH_COUNT = 20
        }
    }

/** What the page shows. */
data class KidsState(
    val loading: LoadingState = LoadingState.Pending,
    val shows: List<KidsShow> = emptyList(),
    val featured: List<BaseItem> = emptyList(),
    val watchNow: List<BaseItem> = emptyList(),
) {
    val isEmpty: Boolean get() = shows.isEmpty() && featured.isEmpty() && watchNow.isEmpty()
}
