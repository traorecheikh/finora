package com.finora.app.core.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Emits each time the user taps the tab they are already on. Tab roots answer by scrolling
 * smoothly back to the top, the gesture every phone user expects.
 */
val LocalTabReselect = staticCompositionLocalOf<SharedFlow<Unit>> { MutableSharedFlow() }

@Composable
fun ScrollToTopOnTabReselect(state: ScrollState) {
    val reselect = LocalTabReselect.current
    LaunchedEffect(reselect, state) { reselect.collect { state.animateScrollTo(0) } }
}

@Composable
fun ScrollToTopOnTabReselect(state: LazyListState) {
    val reselect = LocalTabReselect.current
    LaunchedEffect(reselect, state) { reselect.collect { state.animateScrollToItem(0) } }
}
