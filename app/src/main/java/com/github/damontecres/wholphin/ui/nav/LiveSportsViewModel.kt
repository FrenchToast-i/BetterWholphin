package com.github.damontecres.wholphin.ui.nav

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.LiveSportsService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the top bar's live game fresh.
 *
 * It lives with the navigation shell rather than with a page, because the one-press tune has to
 * work from Home, the libraries, Search and Settings. The service decides whether a refresh is
 * needed, so this costs one 45-second-looped check and no guide query.
 */
@HiltViewModel
class LiveSportsViewModel
    @Inject
    constructor(
        private val liveSportsService: LiveSportsService,
    ) : ViewModel() {
        val snapshot = liveSportsService.snapshot

        init {
            viewModelScope.launch {
                while (isActive) {
                    try {
                        liveSportsService.refreshIfStale()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (_: Exception) {
                        // The service already reports a quiet failure; the bar draws nothing.
                    }
                    delay(POLL_MS)
                }
            }
        }

        private companion object {
            const val POLL_MS = 30_000L
        }
    }
