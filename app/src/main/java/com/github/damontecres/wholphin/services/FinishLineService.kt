package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What is left to watch, in minutes.
 *
 * The app already knows one number that answers that: `BaseItem.timeRemainingOrRuntime` is the
 * resume position already subtracted for a partly watched film or episode. This wraps it in the
 * one place the finish line reads, so the detail page, the player and the pill cannot each guess.
 */
object RemainingRuntime {
    /** Minutes left in [item], rounded up, or null when the library never recorded a runtime. */
    fun minutes(item: BaseItem): Int? {
        if (item.type != org.jellyfin.sdk.model.api.BaseItemKind.MOVIE &&
            item.type != org.jellyfin.sdk.model.api.BaseItemKind.EPISODE
        ) {
            return null
        }
        val remaining = item.timeRemainingOrRuntime ?: return null
        return remaining.inWholeMinutes.toInt().takeIf { it > 0 }
    }
}

/**
 * The bedtime and the clock, so a page can ask the finish line without knowing where either lives.
 *
 * The bedtime is the same preference the sleep timer reads: one evening setting, two surfaces that
 * honour it. A stored zero means "never set" (see [AppPreference.Bedtime]), and the answer then
 * carries no bedtime at all rather than midnight.
 */
@Singleton
class FinishLineService
    @Inject
    constructor(
        private val preferences: DataStore<AppPreferences>,
    ) {
        val bedtimeFlow: Flow<Int?> =
            preferences.data.map { prefs ->
                prefs.interfacePreferences.bedtimeMinutes
                    .takeIf { it > 0 }
                    ?: AppPreference.DEFAULT_BEDTIME_MINUTES
            }

        suspend fun bedtime(): Int? = bedtimeFlow.first()

        /** The verdict for [item] starting now, without a server call: every number is local. */
        suspend fun finish(
            item: BaseItem,
            now: LocalTime = LocalTime.now(),
        ): FinishLinePlanner.Finish =
            FinishLinePlanner.finish(
                startMinutes = now.hour * 60 + now.minute,
                remainingMinutes = RemainingRuntime.minutes(item),
                bedtimeMinutes = bedtime(),
            )
    }
