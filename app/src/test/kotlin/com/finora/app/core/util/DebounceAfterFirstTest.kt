package com.finora.app.core.util

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebounceAfterFirstTest {

    @Test
    fun firstValuePassesWithoutWaiting() = runBlocking {
        val upstream = flow { emit(1); delay(5_000); emit(2) }
        val start = System.nanoTime()
        assertEquals(1, upstream.debounceAfterFirst(1_000).first())
        assertTrue((System.nanoTime() - start) / 1_000_000 < 500)
    }

    @Test
    fun laterBurstsAreCoalesced() = runBlocking {
        val upstream = flow { emit(1); delay(50); emit(2); emit(3); emit(4) }
        assertEquals(listOf(1, 4), upstream.debounceAfterFirst(200).toList())
    }
}
