package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.test.episode
import com.github.damontecres.wholphin.test.movie
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceSearchMatcherTest {
    private fun series(
        id: UUID,
        name: String,
    ) = BaseItemDto(id = id, type = BaseItemKind.SERIES, name = name)

    @Test
    fun `exact title wins over a longer title that contains it`() {
        val exact = movie(name = "Alien")
        val longer = movie(name = "Alien Resurrection")
        val result = chooseVoiceMatch("alien", listOf(longer, exact))
        assertEquals(exact.id, result?.id)
    }

    @Test
    fun `punctuation and case are ignored`() {
        val title = movie(name = "Spider-Man: No Way Home")
        val result = chooseVoiceMatch("spider man no way home", listOf(title))
        assertEquals(title.id, result?.id)
    }

    @Test
    fun `series is preferred over an episode with the same title`() {
        val show = series(UUID.randomUUID(), "The Office")
        val ep = episode(seriesId = show.id, name = "The Office")
        val result = chooseVoiceMatch("The Office", listOf(ep, show))
        assertEquals(show.id, result?.id)
        assertEquals(BaseItemKind.SERIES, result?.type)
    }

    @Test
    fun `episode title is still found`() {
        val show = series(UUID.randomUUID(), "The Office")
        val ep = episode(seriesId = show.id, name = "Goodbye Toby")
        val result = chooseVoiceMatch("goodbye toby", listOf(show, ep))
        assertEquals(ep.id, result?.id)
    }

    @Test
    fun `no match returns null`() {
        assertNull(chooseVoiceMatch("not in the library", listOf(movie(name = "Alien"))))
        assertNull(chooseVoiceMatch("   ", listOf(movie(name = "Alien"))))
    }
}
