package com.finora.app.domain.repository

import com.finora.app.core.ai.SimulationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SimulationRepository @Inject constructor() {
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
