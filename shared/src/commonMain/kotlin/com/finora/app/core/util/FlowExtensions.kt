package com.finora.app.core.util

import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * Like [debounce], but the first value passes at once: a screen shows its figures as soon as
 * they are read, and only later bursts (several writes in a row) are coalesced.
 */
@OptIn(FlowPreview::class)
fun <T> Flow<T>.debounceAfterFirst(timeoutMillis: Long): Flow<T> = flow {
    var first = true
    emitAll(debounce { if (first) { first = false; 0L } else timeoutMillis })
}
