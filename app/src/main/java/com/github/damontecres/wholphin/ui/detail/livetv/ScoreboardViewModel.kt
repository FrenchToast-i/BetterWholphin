package com.github.damontecres.wholphin.ui.detail.livetv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.ScoreboardService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The scores beside the Sports fixtures.
 *
 * It is its own view model rather than part of [LiveTvViewModel] because the guide does not need
 * it: a score is only useful on the page that lists games, and an unreachable scoreboard must not
 * slow the guide down.
 */
@HiltViewModel
class ScoreboardViewModel
    @Inject
    constructor(
        private val scoreboardService: ScoreboardService,
    ) : ViewModel() {
        val scores = scoreboardService.games

        init {
            viewModelScope.launch {
                while (isActive) {
                    try {
                        scoreboardService.refreshIfStale()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (_: Exception) {
                        // Quiet: the fixtures still name the game, the time and the channel.
                    }
                    delay(60_000L)
                }
            }
        }
    }
