package com.github.damontecres.wholphin.ui.playback

import android.view.Gravity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.SleepTimerPlan
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialog
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialogItem
import kotlin.time.Duration.Companion.minutes

/**
 * A running sleep timer.
 *
 * @param minutes the length the viewer chose, which is what the dialog highlights; a timer with a
 *   countdown is still "the 30-minute timer", not "the 7-minute timer"
 * @param remainingSeconds wall-clock seconds left
 */
data class SleepTimerState(
    val minutes: Int,
    val remainingSeconds: Int,
)

/**
 * The picker for the sleep timer: off, or one of the fixed lengths.
 */
@Composable
fun SleepTimerDialog(
    currentMinutes: Int?,
    onDismissRequest: () -> Unit,
    onSelect: (Int?) -> Unit,
) {
    val context = LocalContext.current
    val resources = context.resources
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val gravity = if (isLtr) Gravity.END else Gravity.START
    val off = stringResource(R.string.sleep_timer_off)
    val inLabel = stringResource(R.string.sleep_timer_in)
    val choices =
        buildList<BottomDialogItem<Int?>> {
            add(BottomDialogItem<Int?>(data = null, headline = off, supporting = null))
            SleepTimerPlan.OPTIONS.forEach { minutes ->
                add(
                    BottomDialogItem<Int?>(
                        data = minutes,
                        headline = inLabel.format(resources.formatDuration(minutes.minutes)),
                        supporting = null,
                    ),
                )
            }
        }
    BottomDialog(
        choices = choices,
        onDismissRequest = onDismissRequest,
        onSelectChoice = { _, item -> onSelect(item.data) },
        gravity = gravity,
        currentChoice = choices.firstOrNull { it.data == currentMinutes },
        header = stringResource(R.string.sleep_timer),
    )
}
