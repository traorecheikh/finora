package com.finora.app.core.paging

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn

/** The web keeps everything in memory, so a "page" is simply the whole filtered list. */
actual class PagedData<T : Any>(val items: List<T>)

actual fun <T : Any> emptyPagedData(): PagedData<T> = PagedData(emptyList())

actual fun <T : Any> Flow<PagedData<T>>.cachedPaging(scope: CoroutineScope): Flow<PagedData<T>> =
    shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)

@Composable
actual fun <T : Any> Flow<PagedData<T>>.collectAsPagedItems(key: (T) -> Any): PagedItems<T> {
    val data = collectAsState(initial = null).value
    return remember(data, key) { ListItems(data, key) }
}

private class ListItems<T : Any>(private val data: PagedData<T>?, private val keyOf: (T) -> Any) : PagedItems<T> {
    private val list = data?.items.orEmpty()
    override val itemCount get() = list.size
    override fun get(index: Int) = list.getOrNull(index)
    override fun peek(index: Int) = list.getOrNull(index)
    override fun key(index: Int): Any = keyOf(list[index])
    override val isRefreshing get() = data == null
    override val isComplete get() = data != null
    override val hasError get() = false
    override fun retry() = Unit
}
