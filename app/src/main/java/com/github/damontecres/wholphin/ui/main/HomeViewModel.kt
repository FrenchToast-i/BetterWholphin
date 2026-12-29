package com.github.damontecres.wholphin.ui.main

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.data.model.ServerUserConfig
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.DatePlayedService
import com.github.damontecres.wholphin.services.ExtractedColors
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.HomeDataService
import com.github.damontecres.wholphin.services.HomePageResolvedSettings
import com.github.damontecres.wholphin.services.HomeSettingsService
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.LatestNextUpService
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.ui.collectLatestIn
import com.github.damontecres.wholphin.ui.combinePair
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.detail.music.playMusic
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** A return to Home inside this window reuses the rows instead of re-querying every shelf. */
private const val HOME_REFRESH_TTL_MS = 60_000L

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        val navigationManager: NavigationManager,
        val serverRepository: ServerRepository,
        val serverReportService: ServerReportService,
        private val api: ApiClient,
        private val musicService: MusicService,
        private val navDrawerService: NavDrawerService,
        private val homeSettingsService: HomeSettingsService,
        private val homeDataService: HomeDataService,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val datePlayedService: DatePlayedService,
        private val backdropService: BackdropService,
        private val imageUrlService: ImageUrlService,
        private val userPreferencesService: UserPreferencesService,
        private val mediaManagementService: MediaManagementService,
        private val latestNextUpService: LatestNextUpService,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HomeState.EMPTY)
        val state: StateFlow<HomeState> = _state

        private var dataLoadingJob: Job? = null
        @Volatile
        private var lastLoadedAtMs = 0L

        init {
            datePlayedService.invalidateAll()
            serverRepository.currentUserDtoFlow
                .combinePair(homeSettingsService.currentSettings)
                .collectLatestIn(viewModelScope) { (userDto, settings) ->
                    Timber.v(
                        "Got new userDto & settings, userId=%s, settings?=%s",
                        userDto?.id,
                        settings != HomePageResolvedSettings.EMPTY,
                    )
//                    Timber.v("userDto=%s", userDto)
                    dataLoadingJob?.cancel()
                    if (userDto == null) {
                        Timber.d("UserDto is null")
                        _state.update { HomeState.EMPTY }
                        return@collectLatestIn
                    }
                    if (settings == HomePageResolvedSettings.EMPTY) {
                        Timber.d("Home settings are empty")
                        _state.update { HomeState.EMPTY }
                        return@collectLatestIn
                    }
                    if (userDto.id != settings.userId) {
                        Timber.d("User IDs don't match: %s vs %s", userDto?.id, settings.userId)
                        _state.update { HomeState.EMPTY }
                        return@collectLatestIn
                    }
                    if (state.value.settings.userId != settings.userId) {
                        Timber.d("User changed")
                        _state.update { HomeState.EMPTY }
                    }
                    dataLoadingJob =
                        viewModelScope.launchIO {
                            loadHomeRows(userDto, settings)
                        }
                }
        }

        fun init(force: Boolean = false) {
            viewModelScope.launchIO {
                Timber.d("init HomeViewModel")
                serverRepository.currentUserDto?.let { userDto ->
                    if (dataLoadingJob?.isActive == false) {
                        val settings =
                            homeSettingsService.currentSettings.first { it != HomePageResolvedSettings.EMPTY }
                        val fresh =
                            !force &&
                                state.value.loadingState == LoadingState.Success &&
                                state.value.settings == settings &&
                                SystemClock.elapsedRealtime() - lastLoadedAtMs < HOME_REFRESH_TTL_MS
                        if (fresh) {
                            Timber.v("Home rows are fresh; skipping reload")
                            return@let
                        }
                        if (userDto.id == settings.userId) {
                            dataLoadingJob =
                                viewModelScope.launchIO {
                                    loadHomeRows(userDto, settings)
                                }
                        } else {
                            Timber.d(
                                "Init user IDs don't match: %s vs %s",
                                userDto.id,
                                settings.userId,
                            )
                        }
                    } else {
                        Timber.v("Data loading job is active")
                    }
                }
            }
        }

        suspend fun loadHomeRows(
            userDto: ServerUserConfig,
            settings: HomePageResolvedSettings,
        ) {
            Timber.i("Starting loadHomeRows")
            try {
                val preferences = userPreferencesService.getCurrent()
                val prefs = preferences.appPreferences.homePagePreferences

                val libraries =
                    navDrawerService.getAllUserLibraries(userDto.id, userDto.tvAccess)

                val state = state.value

                // Refreshing if a load has already occurred and the rows haven't significantly changed
                val refresh =
                    state.loadingState == LoadingState.Success && state.settings == settings
                Timber.v(
                    "refresh=%s, state.loadingState=%s, %s rows",
                    refresh,
                    state.loadingState,
                    settings.rows.size,
                )
                _state.update {
                    it.copy(
                        // The page is whole as soon as its rows exist, even as placeholders. It
                        // used to wait for every shelf before drawing anything, so a cold start
                        // that included a slow live-TV query (or a TMDB rail) held the entire
                        // home screen behind a spinner for the better part of a minute. Each row
                        // now draws its own heading and fills in as its query returns; the rows
                        // are independent requests, and the page is not the sum of them.
                        loadingState = LoadingState.Success,
                        refreshState = LoadingState.Loading,
                        settings = settings,
                        homeRows =
                            if (refresh) {
                                it.homeRows
                            } else {
                                // The real headings, so the placeholders read as shelves that are
                                // filling in rather than as a list of anonymous bars.
                                settings.rows.map {
                                    HomeRowLoadingState.Pending(it.title)
                                }
                            },
                    )
                }

                val semaphore = Semaphore(4)

                coroutineScope {
                    val deferred =
                        settings.rows
                            .map { row ->
                                async(WholphinDispatchers.IO) {
                                    semaphore.withPermit {
                                        Timber.v("Fetching row: %s", row)
                                        try {
                                            homeDataService.fetchDataForRow(
                                                row = row.config,
                                                scope = viewModelScope,
                                                prefs = prefs,
                                                userDto = userDto,
                                                libraries = libraries,
                                                limit = prefs.maxItemsPerRow,
                                                isRefresh = refresh,
                                            )
                                        } catch (ex: InvalidStatusException) {
                                            if (ex.status == 404) {
                                                Timber.w(ex, "404 on row %s", row)
                                                HomeRowLoadingState.Success(
                                                    row.title,
                                                    emptyList(),
                                                )
                                            } else {
                                                Timber.e(
                                                    ex,
                                                    "Error %s on row %s",
                                                    ex.status,
                                                    row,
                                                )
                                                HomeRowLoadingState.Error(
                                                    row.title,
                                                    exception = ex,
                                                )
                                            }
                                        } catch (ex: CancellationException) {
                                            throw ex
                                        } catch (ex: Exception) {
                                            Timber.e(ex, "Error on row %s", row)
                                            HomeRowLoadingState.Error(
                                                row.title,
                                                exception = ex,
                                            )
                                        }
                                    }
                                }
                            }
    
                    // Replace rows as they complete, on a first load as well as on a refresh.
                    val remaining = deferred.withIndex().toMutableList()
                    while (remaining.isNotEmpty()) {
                        val (rowIndex, rowData) =
                            select {
                                // "Return" the first remaining that is completed
                                remaining
                                    .forEach { (rowIndex, deferred) ->
                                        deferred.onAwait { rowIndex to it }
                                    }
                            }
                        Timber.v("Got row data index=%s", rowIndex)
                        remaining.removeIf { it.index == rowIndex }
                        _state.update { state ->
                            val newRows =
                                state.homeRows.toMutableList().apply {
                                    set(rowIndex, rowData)
                                }
                            state.copy(
                                homeRows = newRows,
                            )
                        }
                    }
                }
                _state.update {
                    it.copy(
                        loadingState = LoadingState.Success,
                        refreshState = LoadingState.Success,
                    )
                }
                lastLoadedAtMs = SystemClock.elapsedRealtime()
                Timber.d("Home page load complete")
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Exception during home page loading")
                if (state.value.loadingState == LoadingState.Success) {
                    showToast(context, "Error refreshing home: ${ex.localizedMessage}")
                    _state.update { it.copy(refreshState = LoadingState.Error(ex)) }
                } else {
                    _state.update {
                        it.copy(loadingState = LoadingState.Error(ex))
                    }
                }
            }
        }

        fun setWatched(
            itemId: UUID,
            played: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setWatched(itemId, played)
            withContext(WholphinDispatchers.Main) {
                init(force = true)
            }
        }

        fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setFavorite(itemId, favorite)
            withContext(WholphinDispatchers.Main) {
                init(force = true)
            }
        }

        fun updateBackdrop(item: BaseItem) {
            viewModelScope.launchIO {
                val url =
                    if (item.type == BaseItemKind.GENRE) {
                        item.imageUrlOverride
                    } else {
                        imageUrlService.getItemImageUrl(item, ImageType.BACKDROP)
                    }
                if (url != null) {
                    backdropService.submit(item)
                } else {
                    // A shelf card with no landscape art (a live programme) must not leave the
                    // hero's artwork sitting behind the shelves. Fall back to the neutral glass
                    // backdrop instead of keeping the last frame.
                    backdropService.clearBackdrop()
                }
            }
        }

        /**
         * Palette for the Home screen's ambient light.
         *
         * Shares the backdrop service's LRU cache, so cards already visited by focus do not
         * decode their artwork again.
         */
        suspend fun extractColorsFromBackdrop(imageUrl: String?): ExtractedColors? =
            backdropService.extractColorsFromBackdrop(imageUrl)

        fun deleteItem(
            position: RowColumn,
            item: BaseItem,
        ) {
            deleteItem(context, mediaManagementService, item) {
                viewModelScope.launchDefault {
                    _state.update {
                        val row =
                            it.homeRows.getOrNull(position.row) as? HomeRowLoadingState.Success
                                ?: return@update it
                        // The row can have reloaded while the menu was open, so find the deleted
                        // item by id instead of trusting the remembered column, and never remove
                        // past the end of the current list.
                        val removeIndex =
                            row.items
                                .indexOfFirst { candidate -> candidate?.id == item.id }
                                .takeIf { index -> index >= 0 }
                                ?: position.column
                        if (removeIndex !in row.items.indices) return@update it
                        val newRow = row.items.toMutableList().apply { removeAt(removeIndex) }
                        it.copy(
                            homeRows =
                                it.homeRows.toMutableList().apply {
                                    set(position.row, row.copy(items = newRow))
                                },
                        )
                    }
                }
            }
        }

        fun canDelete(
            item: BaseItem,
            appPreferences: AppPreferences,
        ): Boolean = mediaManagementService.canDelete(item, appPreferences)

        fun removeFromNextUp(item: BaseItem) {
            if (item.type == BaseItemKind.EPISODE) {
                viewModelScope.launchDefault {
                    serverRepository.currentUser?.id?.let { userId ->
                        latestNextUpService.removeFromNextUp(userId, item)
                        init(force = true)
                    }
                }
            } else {
                Timber.w("Item is not an episode %s", item.id)
            }
        }

        fun playMusic(item: BaseItem) = playMusic(api, musicService, item)
    }

data class HomeState(
    val loadingState: LoadingState,
    val refreshState: LoadingState,
    val homeRows: List<HomeRowLoadingState>,
    val settings: HomePageResolvedSettings,
) {
    companion object {
        val EMPTY =
            HomeState(
                LoadingState.Pending,
                LoadingState.Pending,
                emptyList(),
                HomePageResolvedSettings.EMPTY,
            )
    }
}

/**
 * Whether a row is a "is watching" type
 */
private fun isWatchingRow(row: HomeRowConfig) =
    row is HomeRowConfig.ContinueWatching ||
        row is HomeRowConfig.NextUp ||
        row is HomeRowConfig.ContinueWatchingCombined
