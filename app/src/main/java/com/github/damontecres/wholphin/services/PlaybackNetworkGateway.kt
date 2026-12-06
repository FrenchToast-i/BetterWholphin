package com.github.damontecres.wholphin.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the player's shared HTTP stack needs to know about the screen it is serving.
 *
 * The stack is built by Hilt before any page exists, so it cannot ask a ViewModel; this is the one
 * piece of per-session state it reads. [streamBase] is the personal stream server's address while
 * a stream from it owns the screen and null otherwise, which is what keeps an ordinary playback
 * session's requests exactly as they were. It is set when a stream session starts and cleared when
 * it ends, so a crash in the middle of one can never leave the next film's requests stripped of
 * their credential.
 */
object PlaybackNetworkGateway {
    private val _streamBase = MutableStateFlow<String?>(null)

    /** The stream server's address while its stream is on screen, else null. */
    val streamBase: StateFlow<String?> = _streamBase

    /** Which session holds the screen; guarded because it moves between main and IO. */
    private val owner = java.util.concurrent.atomic.AtomicLong(0L)
    private val issued = java.util.concurrent.atomic.AtomicLong(0L)

    /** Claims the screen for a stream session and returns the handle it releases with. */
    fun beginStream(streamBase: String): Long {
        val token = issued.incrementAndGet()
        owner.set(token)
        _streamBase.value = streamBase
        return token
    }

    /**
     * Releases the claim, if it is still the one holding the screen.
     *
     * A page that is shutting down after a hand-off to the library must not clear the stream the
     * shell has already opened in its place, so only the current owner can release.
     */
    fun endStream(token: Long) {
        if (owner.compareAndSet(token, 0L)) _streamBase.value = null
    }
}
