package com.pocketpets.app.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Runs [work] for as long as this flow is being collected. */
fun <T> Flow<T>.alongside(work: CoroutineScope.() -> Unit): Flow<T> =
    flow {
        coroutineScope {
            work()
            emitAll(this@alongside)
        }
    }
