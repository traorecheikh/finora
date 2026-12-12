package com.finora.app.core.paging

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

actual typealias PagedData<T> = PagingData<T>

actual fun <T : Any> emptyPagedData(): PagedData<T> = PagingData.empty()

actual fun <T : Any> Flow<PagedData<T>>.cachedPaging(scope: CoroutineScope): Flow<PagedData<T>> = cachedIn(scope)

@Composable
actual fun <T : Any> Flow<PagedData<T>>.collectAsPagedItems(key: (T) -> Any): PagedItems<T> {
    val items = collectAsLazyPagingItems()
    return remember(items, key) { LazyPagingAdapter(items, key) }
}

private class LazyPagingAdapter<T : Any>(
    private val items: LazyPagingItems<T>,
    private val keyOf: (T) -> Any,
) : PagedItems<T> {
    override val itemCount get() = items.itemCount
    override fun get(index: Int) = items[index]
    override fun peek(index: Int) = items.peek(index)
    override fun key(index: Int): Any = items.peek(index)?.let(keyOf) ?: "placeholder-$index"
    override val isRefreshing get() = items.loadState.refresh is LoadState.Loading
    override val isComplete get() = items.loadState.append.endOfPaginationReached
    override val hasError
        get() = listOf(items.loadState.refresh, items.loadState.append, items.loadState.prepend)
            .any { it is LoadState.Error }
    override fun retry() = items.retry()
}
