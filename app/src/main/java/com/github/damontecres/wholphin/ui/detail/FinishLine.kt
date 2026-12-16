package com.github.damontecres.wholphin.ui.detail

import android.text.format.DateUtils
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.WholphinApplication
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.FinishLinePlanner
import com.github.damontecres.wholphin.services.FinishLineService
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

private const val MINUTES_PER_DAY = FinishLinePlanner.MINUTES_PER_DAY

/**
 * "Ends at 11:05 · before bed", under the play buttons.
 *
 * The one line that makes a bedtime real: every other surface reasons from taste, and a viewer
 * sitting down at 10:40 with an 11:30 bedtime is asking a different question. The app already
 * knows the runtime, the position and the bedtime, so the answer costs no server call.
 *
 * It says nothing at all when there is nothing to compare — no runtime on the item, or a title
 * that is not a film or episode — rather than drawing a reassuring guess.
 */
@Composable
fun FinishLine(
    item: BaseItem,
    modifier: Modifier = Modifier,
    viewModel: FinishLineViewModel = hiltViewModel(),
) {
    LaunchedEffect(item.id, item.data.userData?.playbackPositionTicks) {
        viewModel.compute(item)
    }
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val current = plan ?: return
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    Text(
        text = finishLineCopy(current),
        style =
            when {
                glass -> GlassType.meta
                expressive -> MaterialTheme.typography.labelLarge
                else -> MaterialTheme.typography.labelMedium
            },
        color =
            if (current.overrun) {
                MaterialTheme.colorScheme.tertiary
            } else if (expressive) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                Color.White.copy(alpha = 0.72f)
            },
        modifier = modifier.padding(PaddingValues(top = 8.dp, start = 2.dp)),
    )
}

/** The plan plus the sentences it produces, in the viewer's own clock format. */
data class FinishLinePlan(
    val finish: FinishLinePlanner.Finish,
    val endTime: String,
)

/** The sentence. An overrun is the only one worth the accent colour. */
@Composable
fun finishLineCopy(plan: FinishLinePlan): String {
    val finish = plan.finish
    return when (finish.verdict) {
        FinishLinePlanner.Verdict.FITS -> stringResourceFits(plan.endTime)
        FinishLinePlanner.Verdict.TIGHT ->
            if (finish.overByMinutes > 0) {
                stringResourceOver(finish.overByMinutes, plan.endTime)
            } else {
                stringResourceTight(plan.endTime)
            }
        FinishLinePlanner.Verdict.OVERRUN -> stringResourceOver(finish.overByMinutes, plan.endTime)
        FinishLinePlanner.Verdict.UNKNOWN -> ""
    }
}

/** Whether the line should be drawn at all. */
val FinishLinePlan.overrun: Boolean
    get() = finish.verdict == FinishLinePlanner.Verdict.OVERRUN || finish.overByMinutes > 0

@Composable
private fun stringResourceFits(endTime: String): String =
    androidx.compose.ui.res.stringResource(R.string.finish_line_fits, endTime)

@Composable
private fun stringResourceTight(endTime: String): String =
    androidx.compose.ui.res.stringResource(R.string.finish_line_tight, endTime)

@Composable
private fun stringResourceOver(
    overBy: Int,
    endTime: String,
): String = androidx.compose.ui.res.stringResource(R.string.finish_line_over_minutes, overBy, endTime)

/** One line, computed once per title: the bedtime and the runtime are both local. */
@HiltViewModel
class FinishLineViewModel
    @Inject
    constructor(
        private val service: FinishLineService,
    ) : ViewModel() {
        private val _plan = MutableStateFlow<FinishLinePlan?>(null)
        val plan = _plan.asStateFlow()

        fun compute(item: BaseItem) {
            viewModelScope.launch {
                val now = LocalTime.now()
                val finish = service.finish(item, now)
                val endMinutes: Int
                if (finish.known) {
                    val raw: Int = now.hour * 60 + now.minute + finish.overByMinutes
                    endMinutes = ((raw % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
                    _plan.value = FinishLinePlan(finish = finish, endTime = formatClockTime(endMinutes))
                } else {
                    _plan.value = null
                }
            }
        }
    }

/** The end time in the viewer's locale: "23:05" or "11:05 PM" without a format string. */
internal fun formatClockTime(minutesOfDay: Int): String {
    val midnight =
        Instant
            .now()
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    return DateUtils.formatDateTime(
        WholphinApplication.instance,
        midnight + minutesOfDay * 60_000L,
        DateUtils.FORMAT_SHOW_TIME,
    )
}
