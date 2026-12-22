package com.pocketpets.app.util

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.testing.FakeClock
import org.junit.Test
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class RateLimiterTest {
    private val clock = FakeClock(Instant.parse("2026-01-01T12:00:00Z"))

    private fun limiter(max: Int) = RateLimiter(maxInWindow = max, window = 10.minutes, clock = clock)

    private fun wait(minutes: Int) = clock.advanceBy(minutes.minutes.inWholeMilliseconds)

    @Test fun `allows calls up to the limit and refuses the rest`() {
        val limiter = limiter(3)
        assertThat(List(5) { limiter.tryAcquire(1) }).containsExactly(true, true, true, false, false).inOrder()
    }

    @Test fun `each call frees up on its own once it leaves the window`() {
        val limiter = limiter(2)
        limiter.tryAcquire(1)
        wait(6)
        limiter.tryAcquire(1)
        wait(5) // The first call is 11 minutes old, the second only 5.
        assertThat(List(2) { limiter.tryAcquire(1) }).containsExactly(true, false).inOrder()
    }

    @Test fun `a call exactly as old as the window still counts`() {
        val limiter = limiter(1)
        limiter.tryAcquire(1)
        wait(10)
        assertThat(limiter.tryAcquire(1)).isFalse()
        clock.advanceBy(1)
        assertThat(limiter.tryAcquire(1)).isTrue()
    }

    @Test fun `refused calls do not extend the wait`() {
        val limiter = limiter(1)
        limiter.tryAcquire(1)
        wait(9)
        limiter.tryAcquire(1)
        wait(2)
        assertThat(limiter.tryAcquire(1)).isTrue()
    }

    @Test fun `each id has its own count`() {
        val limiter = limiter(1)
        assertThat(limiter.tryAcquire(1)).isTrue()
        assertThat(limiter.tryAcquire(2)).isTrue()
        assertThat(limiter.tryAcquire(1)).isFalse()
    }

    @Test fun `callers on several threads share exactly the limit`() {
        repeat(20) {
            val limiter = limiter(2_000)
            val allowed = AtomicInteger()
            val start = CyclicBarrier(8)
            List(8) {
                thread {
                    start.await()
                    repeat(1_000) { if (limiter.tryAcquire(1)) allowed.incrementAndGet() }
                }
            }.forEach { it.join() }
            assertThat(allowed.get()).isEqualTo(2_000)
        }
    }
}
