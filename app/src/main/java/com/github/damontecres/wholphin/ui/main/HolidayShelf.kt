package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowViewOptions
import com.github.damontecres.wholphin.services.HolidayService
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.playback.isPlayKeyUp
import com.github.damontecres.wholphin.ui.playback.playable
import com.github.damontecres.wholphin.ui.theme.ChristmasMode
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/**
 * The home page's holiday shelf, on every entry during the season.
 *
 * Hidden outside the season, so the query is never made in July. A query that fails leaves the row
 * hidden rather than drawing an error between two library rows.
 */
@HiltViewModel
class HolidayViewModel
    @Inject
    constructor(
        private val service: HolidayService,
        private val serverRepository: ServerRepository,
    ) : ViewModel() {
        private val _items = MutableStateFlow<List<BaseItem>>(emptyList())
        val items = _items.asStateFlow()

        private var job: Job? = null
        private var loadedFor: UUID? = null

        fun refresh(today: LocalDate = LocalDate.now()) {
            if (!ChristmasMode.wantsHolidayShelf(today.monthValue, today.dayOfMonth)) {
                _items.value = emptyList()
                return
            }
            job?.cancel()
            job =
                viewModelScope.launch {
                    try {
                        val userId =
                            withTimeoutOrNull(USER_TIMEOUT_MS) {
                                serverRepository.currentUserFlow.filterNotNull().first()
                            }?.id ?: return@launch
                        if (loadedFor == userId && _items.value.isNotEmpty()) return@launch
                        val result =
                            withContext(WholphinDispatchers.IO) {
                                service.recommendations(userId)
                            }.orEmpty()
                        _items.value = result
                        loadedFor = if (result.isEmpty()) null else userId
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w("Holiday shelf hidden: %s", ex.javaClass.simpleName)
                    }
                }
        }

        companion object {
            private const val USER_TIMEOUT_MS = 8_000L

            /** Fewer than this is a failed query, not a shelf. */
            const val MIN_VISIBLE = 4
        }
    }

/**
 * "Happy holidays" — the Christmas films the library already owns.
 *
 * Ordinary library cards, so they carry the same posters, progress and detail page as every other
 * row. The heading is dated by [ChristmasMode]'s greeting on the two days a viewer knows.
 */
@Composable
fun HolidayShelf(
    items: List<BaseItem>,
    onClickItem: (BaseItem) -> Unit,
    onPlayItem: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
    onFocusItem: ((BaseItem?) -> Unit)? = null,
) {
    if (items.size < HolidayViewModel.MIN_VISIBLE) return
    val glass = LocalLiquidGlass.current
    // One line of gold under the heading: why this shelf exists in December.
    val subtitle: @Composable () -> Unit = {
        Text(
            text = stringResource(R.string.holiday_shelf_subtitle),
            style = if (glass) GlassType.meta else MaterialTheme.typography.labelSmall,
            color =
                if (LocalMaterialExpressive.current) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    Color.White.copy(alpha = 0.66f)
                },
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        )
    }
    ItemRow(
        title = stringResource(R.string.holiday_shelf_title),
        items = items,
        onClickItem = { _, item -> onClickItem(item) },
        onLongClickItem = { _, item -> onClickItem(item) },
        horizontalPadding = 16.dp,
        subtitle = subtitle,
        cardContent = { index, item, cardModifier, onClick, onLongClick ->
            if (item != null) {
                val onKey =
                    remember(item) {
                        { event: androidx.compose.ui.input.key.KeyEvent ->
                            if (isPlayKeyUp(event) && item.playable) {
                                onPlayItem(item)
                                true
                            } else {
                                false
                            }
                        }
                    }
                HomePageCardContent(
                    index = index,
                    item = item,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    viewOptions = HomeRowViewOptions(),
                    modifier =
                        cardModifier
                            .onFocusChanged { if (it.isFocused) onFocusItem?.invoke(item) }
                            .onKeyEvent { onKey(it) },
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}
