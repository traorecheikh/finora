package com.finora.app.core.paging

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/** A pageable stream of rows: androidx.paging on Android, a plain list on the web. */
expect class PagedData<T : Any>

expect fun <T : Any> emptyPagedData(): PagedData<T>

expect fun <T : Any> Flow<PagedData<T>>.cachedPaging(scope: CoroutineScope): Flow<PagedData<T>>

/** What a lazy list needs from paged rows, independent of the paging library. */
interface PagedItems<T : Any> {
    val itemCount: Int
    operator fun get(index: Int): T?
    fun peek(index: Int): T?
    fun key(index: Int): Any
    /** First load still running. */
    val isRefreshing: Boolean
    /** All pages are loaded. */
    val isComplete: Boolean
    /** Some page failed to load. */
    val hasError: Boolean
    fun retry()
}

@Composable
expect fun <T : Any> Flow<PagedData<T>>.collectAsPagedItems(key: (T) -> Any): PagedItems<T>
