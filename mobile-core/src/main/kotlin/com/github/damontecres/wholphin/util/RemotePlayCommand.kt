package com.github.damontecres.wholphin.util

import org.jellyfin.sdk.model.api.GeneralCommandType
import java.util.UUID

/**
 * A "Play" command sent by another Jellyfin client (for example the mobile app's Play on TV).
 */
data class RemotePlayTarget(
    val itemId: UUID,
    val positionMs: Long,
)

/**
 * Parses the arguments of Jellyfin's Play general command.
 *
 * Jellyfin sends `ItemId` (or `ItemIds`) and `StartPositionTicks` in the command arguments. Some
 * server versions wrap the list in JSON, so a UUID is extracted from either field.
 */
object RemotePlayCommand {
    private val uuidRegex =
        Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    fun isCastCommand(type: GeneralCommandType?): Boolean = type == GeneralCommandType.PLAY

    fun parse(arguments: Map<String, String?>?): RemotePlayTarget? {
        if (arguments == null) return null
        val raw = arguments["ItemId"] ?: arguments["ItemIds"] ?: arguments["itemId"] ?: return null
        val id = uuidRegex.find(raw)?.value?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return null
        val ticks =
            (arguments["StartPositionTicks"] ?: arguments["startPositionTicks"])
                ?.trim()
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        return RemotePlayTarget(itemId = id, positionMs = ticks / 10_000L)
    }
}
