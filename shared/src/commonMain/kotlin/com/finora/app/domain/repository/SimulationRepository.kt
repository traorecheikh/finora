package com.finora.app.domain.repository

import com.finora.app.core.compat.Synchronized

import com.finora.app.core.ai.SimulationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SimulationRepository() {
    private val _latestResult = MutableStateFlow<SimulationResult?>(null)
    val latestResult: StateFlow<SimulationResult?> = _latestResult.asStateFlow()

    private var lastInputFingerprint: String = ""

    @Synchronized
    fun storeResult(result: SimulationResult, fingerprint: String) {
        lastInputFingerprint = fingerprint
        _latestResult.value = result
    }

    @Synchronized
    fun isCacheValid(currentFingerprint: String): Boolean {
        return lastInputFingerprint == currentFingerprint
    }
}
