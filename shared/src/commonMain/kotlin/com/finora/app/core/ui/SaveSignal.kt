package com.finora.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Raised by a ViewModel once a write has really landed in the database. The screen answers
 * with the success haptic ([ConfirmOnSave]), so the phone never says "done" for a save that
 * then fails or is skipped.
 */
class SaveSignal {
    private val flow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val events: SharedFlow<Unit> = flow.asSharedFlow()
    fun saved() { flow.tryEmit(Unit) }
}

/** Plays the confirm haptic each time [signal] reports a completed save. */
@Composable
fun ConfirmOnSave(signal: SaveSignal) {
    val haptics = rememberFinoraHaptics()
    LaunchedEffect(signal) { signal.events.collect { haptics.confirm() } }
}
