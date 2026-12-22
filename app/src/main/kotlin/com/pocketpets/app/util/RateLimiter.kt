package com.pocketpets.app.util

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Allows at most [maxInWindow] calls per id in any stretch of [window]. Counts
 * are kept in memory only. Safe to call from several threads.
 */
class RateLimiter(
    private val maxInWindow: Int,
    private val window: Duration,
    private val clock: Clock,
) {
    private val allowedAt = mutableMapOf<Long, ArrayDeque<Instant>>()

    /** Counts a call for [id] and returns true, or returns false if it is over the limit. */
    @Synchronized
    fun tryAcquire(id: Long): Boolean {
        val now = clock.now()
        val recent = allowedAt.getOrPut(id) { ArrayDeque() }
        while (recent.isNotEmpty() && now - recent.first() > window) recent.removeFirst()
        if (recent.size >= maxInWindow) return false
        recent.addLast(now)
        return true
    }
}
