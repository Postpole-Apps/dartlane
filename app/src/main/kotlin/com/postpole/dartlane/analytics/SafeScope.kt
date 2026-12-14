package com.postpole.dartlane.analytics

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.cancellation.CancellationException

/**
 * Handler that records an uncaught coroutine exception as one non-fatal and swallows it.
 * [CancellationException] is never reported.
 */
fun safeExceptionHandler(analytics: Analytics): CoroutineExceptionHandler =
    CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        runCatching { analytics.recordNonFatal(throwable) }
    }

/** App-start scope whose uncaught failures are reported as non-fatals instead of crashing. */
fun safeScope(
    analytics: Analytics,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher + safeExceptionHandler(analytics))
