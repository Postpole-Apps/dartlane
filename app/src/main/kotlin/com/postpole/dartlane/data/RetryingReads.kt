package com.postpole.dartlane.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retryWhen
import kotlin.coroutines.cancellation.CancellationException

/**
 * Keeps a storage read flow alive across transient failures: each failure runs [onFailure] (record it,
 * optionally emit a fallback value), then the upstream is collected again after a growing delay. After
 * [maxRetries] retries the failure is swallowed and the flow ends, so the last value stays.
 * [CancellationException] is never retried or swallowed.
 */
internal fun <T> Flow<T>.retryReads(
    maxRetries: Int = 5,
    initialDelayMs: Long = 1_000,
    maxDelayMs: Long = 30_000,
    onFailure: suspend FlowCollector<T>.(Throwable) -> Unit,
): Flow<T> = retryWhen { cause, attempt ->
    if (cause is CancellationException) return@retryWhen false
    onFailure(cause)
    if (attempt >= maxRetries) return@retryWhen false
    delay((initialDelayMs shl attempt.toInt().coerceAtMost(20)).coerceAtMost(maxDelayMs))
    true
}.catch { e -> if (e is CancellationException) throw e }
