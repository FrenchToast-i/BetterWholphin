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
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.LoadingState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
        private val seed = (System.currentTimeMillis() / 3_600_000L).toInt()

        /** The catalog, kept so a tap becomes the video it came from. */
        private var videos: List<PbsVideo> = emptyList()
        private var shows: List<PbsShow> = emptyList()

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
         * Each show's videos are fetched and then proved one show at a time: a show joins the page
         * as soon as its videos are known to play, so the shelf fills in front of the viewer
         * instead of holding a spinner until the last show has answered. A show with nothing that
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
            val proving = mutableListOf<Deferred<Pair<PbsShow, List<PbsVideo>>?>>()
            coroutineScope {
                val gate = Semaphore(PROOF_PARALLEL)
                all.forEach { show ->
                    proving +=
                        async {
                            gate.withPermit {
                                try {
                                    pbsService.playable(pbsService.videos(show.slug))
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { show to it }
                                } catch (ex: CancellationException) {
                                    throw ex
                                } catch (ex: Exception) {
                                    Timber.w(ex, "No PBS videos for %s", show.slug)
                                    null
                                }
                            }
                        }
                }
                val playlists = mutableListOf<Pair<PbsShow, List<PbsVideo>>>()
                _state.value = KidsState(loading = LoadingState.Loading)
                for (answer in proving) {
                    val proven = answer.await() ?: continue
                    playlists += proven
                    _state.value = KidsState(
                        loading = LoadingState.Loading,
                        shows = playlists.map { (show, videos) -> KidsItems.show(show, videos) },
                        featured = featured(playlists),
                        watchNow = watchNow(playlists),
                    )
                }
                shows = playlists.map { it.first }
                videos = playlists.flatMap { it.second }
                _state.value =
                    KidsState(
                        loading = LoadingState.Success,
                        shows = playlists.map { (show, videos) -> KidsItems.show(show, videos) },
                        featured = featured(playlists),
                        watchNow = watchNow(playlists),
                    )
            }
        }

        private fun featured(playlists: List<Pair<PbsShow, List<PbsVideo>>>): List<BaseItem> {
            val first = playlists.mapNotNull { (show, list) -> list.firstOrNull()?.let { show to it } }
            // A stable rotation rather than a shuffle: the page settles as more shows arrive.
            val start = if (first.isEmpty()) 0 else seed % first.size
            return (first.drop(start) + first.take(start))
                .take(HERO_COUNT)
                .map { (show, video) -> KidsItems.video(show, video) }
        }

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
