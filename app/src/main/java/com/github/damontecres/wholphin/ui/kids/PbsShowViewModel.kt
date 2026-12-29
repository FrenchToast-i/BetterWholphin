package com.github.damontecres.wholphin.ui.kids

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.pbs.PbsKidsService
import com.github.damontecres.wholphin.services.pbs.PbsShow
import com.github.damontecres.wholphin.services.pbs.PbsVideo
import com.github.damontecres.wholphin.ui.launchIO
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * One PBS KIDS show's videos, and playing one of them.
 *
 * The show is asked for by the slug the shelf opened it with; [PbsShowState.showSlug] stays null
 * until a show page asks for one, which is what tells the kids route whether it is the shelf or a
 * show.
 */
@HiltViewModel
class PbsShowViewModel
    @Inject
    constructor(
        private val pbsService: PbsKidsService,
        private val player: KidsPlayer,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PbsShowState())
        val state: StateFlow<PbsShowState> = _state

        private var loadedSlug: String? = null
        private var loadJob: Job? = null
        private var videos: List<PbsVideo> = emptyList()

        fun load(
            slug: String,
            title: String,
        ) {
            if (loadedSlug == slug) return
            loadedSlug = slug
            // A second show opened before the first finished must not let the older answer
            // overwrite the page the viewer is looking at.
            loadJob?.cancel()
            _state.value = PbsShowState(loading = true, showSlug = slug, showTitle = title)
            loadJob =
                viewModelScope.launch {
                    try {
                        // Only the videos that play right now: a show page lists what the viewer can
                        // press, not what PBS used to publish. The first screen checks just enough
                        // titles to draw the grid, then the rest stream in behind it.
                        val catalog = pbsService.videos(slug)
                        val list = pbsService.playable(catalog, SHOW_VERIFY)
                        if (loadedSlug != slug) return@launch
                        videos = list
                        val show = PbsShow(slug = slug, title = title)
                        _state.value =
                            PbsShowState(
                                loading = false,
                                items = list.map { KidsItems.video(show, it) },
                                heroImage = list.firstOrNull()?.image,
                                showSlug = slug,
                                showTitle = title,
                            )
                        val more = pbsService.playable(catalog, SHOW_VERIFY_MORE)
                        if (loadedSlug != slug) return@launch
                        if (more.size > list.size) {
                            videos = more
                            _state.value =
                                PbsShowState(
                                    loading = false,
                                    items = more.map { KidsItems.video(show, it) },
                                    heroImage = more.firstOrNull()?.image,
                                    showSlug = slug,
                                    showTitle = title,
                                )
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w("Could not load the PBS show %s: %s", slug, ex.javaClass.simpleName)
                        if (loadedSlug == slug) {
                            // Let the next visit try again instead of remembering the failed slug.
                            loadedSlug = null
                            _state.value =
                                PbsShowState(
                                    loading = false,
                                    showSlug = slug,
                                    showTitle = title,
                                    error = true,
                                )
                        }
                    }
                }
        }

        /** Reload a show page after a failed load. */
        fun retry() {
            val current = _state.value
            val slug = current.showSlug ?: return
            loadedSlug = null
            load(slug, current.showTitle.orEmpty())
        }

        fun play(item: BaseItem) {
            val video = videos.firstOrNull { pbsItemId(it.id) == item.id } ?: return
            val title = _state.value.showTitle
            val slug = _state.value.showSlug
            viewModelScope.launchIO {
                player.play(title, slug, video)
            }
        }

        private companion object {
            /** Newest titles proved playable for one show page's first screen. */
            const val SHOW_VERIFY = 12

            /** Additional titles proved after the grid is on screen. */
            const val SHOW_VERIFY_MORE = 36
        }
    }

data class PbsShowState(
    val loading: Boolean = true,
    val items: List<BaseItem> = emptyList(),
    val heroImage: String? = null,
    val showSlug: String? = null,
    val showTitle: String? = null,
    val error: Boolean = false,
)
