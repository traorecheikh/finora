package com.finora.app.core.platform

import com.finora.app.core.platform.ioDispatcher

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow

/** Runs [block] atomically against the app database (Room transaction on Android). */
interface DbTransactionRunner {
    suspend fun <R> inTransaction(block: suspend () -> R): R
}

/** Periodic safety snapshot of all data (Android: SQLite backup file; web: no-op). */
interface AutoBackup {
    suspend fun createSnapshot(): Result<Unit>
}

/** Dismisses the system notification for a Wave suggestion once it has been handled. */
interface WaveNotifications {
    fun cancel(suggestionId: Long)
}

/** Generative assistant backend (Gemini on Android; unavailable on the web). */
interface AssistantAi {
    fun isAvailable(): Boolean
    fun generateStreamingResponse(prompt: String, contextData: String): Flow<String>
}

/** Dispatcher for blocking work: ioDispatcher on Android, the default dispatcher on Wasm. */
expect val ioDispatcher: CoroutineDispatcher
