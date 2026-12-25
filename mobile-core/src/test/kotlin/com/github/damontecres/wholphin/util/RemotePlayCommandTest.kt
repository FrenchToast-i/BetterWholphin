package com.github.damontecres.wholphin.util

import org.jellyfin.sdk.model.api.GeneralCommandType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class RemotePlayCommandTest {
    private val id = UUID.fromString("12345678-1234-1234-1234-123456789abc")

    @Test
    fun parsesItemIdAndPosition() {
        val target =
            RemotePlayCommand.parse(
                mapOf(
                    "ItemId" to id.toString(),
                    "StartPositionTicks" to "600000000",
                ),
            )
        assertEquals(id, target?.itemId)
        assertEquals(60_000L, target?.positionMs)
    }

    @Test
    fun parsesJsonWrappedItemIds() {
        val target =
            RemotePlayCommand.parse(
                mapOf("ItemIds" to "[\"$id\"]"),
            )
        assertEquals(id, target?.itemId)
        assertEquals(0L, target?.positionMs)
    }

    @Test
    fun rejectsMissingOrInvalidArguments() {
        assertNull(RemotePlayCommand.parse(null))
        assertNull(RemotePlayCommand.parse(mapOf("ItemId" to "not-a-guid")))
        assertNull(RemotePlayCommand.parse(mapOf("StartPositionTicks" to "10")))
    }

    @Test
    fun onlyPlayIsACastCommand() {
        assertTrue(RemotePlayCommand.isCastCommand(GeneralCommandType.PLAY))
        assertFalse(RemotePlayCommand.isCastCommand(GeneralCommandType.DISPLAY_MESSAGE))
        assertFalse(RemotePlayCommand.isCastCommand(null))
    }
}
