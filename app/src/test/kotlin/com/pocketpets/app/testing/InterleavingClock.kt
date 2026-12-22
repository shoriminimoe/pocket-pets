package com.pocketpets.app.testing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Runs another change in the middle of a pet update. The repository asks for
 * the time after it reads the pet and before it writes it back, so the change
 * lands in that gap if nothing holds it off. If something does, the update
 * goes on after a second and the change finishes when it can: call [join].
 */
class InterleavingClock(
    private val delegate: Clock,
) : Clock {
    private val pending = AtomicReference<(suspend () -> Unit)?>()

    @Volatile private var running: Job? = null

    fun duringNextUpdate(change: suspend () -> Unit) {
        pending.set(change)
    }

    suspend fun join() = checkNotNull(running) { "The change never started" }.join()

    override fun now(): Instant {
        pending.getAndSet(null)?.let { change ->
            val job = CoroutineScope(Dispatchers.IO).launch { change() }
            running = job
            runBlocking { withTimeoutOrNull(1.seconds) { job.join() } }
        }
        return delegate.now()
    }
}
