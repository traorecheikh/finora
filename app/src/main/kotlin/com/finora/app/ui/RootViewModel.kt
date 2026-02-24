package com.finora.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager,
    private val processRecurringRulesUseCase: ProcessRecurringRulesUseCase
) : ViewModel() {

    val isOnboardingCompleted: StateFlow<Boolean?> = preferenceManager.isOnboardingCompleted
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val isDarkMode: StateFlow<Boolean> = preferenceManager.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val appLockEnabled: StateFlow<Boolean> = preferenceManager.appLockEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val appLockTimeoutMinutes: StateFlow<Int> = preferenceManager.appLockTimeoutMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    private val _requiresAppUnlock = MutableStateFlow(false)
    val requiresAppUnlock: StateFlow<Boolean> = _requiresAppUnlock.asStateFlow()

    private val _isBottomBarVisible = MutableStateFlow(true)
    val isBottomBarVisible: StateFlow<Boolean> = _isBottomBarVisible.asStateFlow()

    private val _waveEditRequestId = MutableStateFlow<Long?>(null)
    val waveEditRequestId: StateFlow<Long?> = _waveEditRequestId.asStateFlow()

    private var backgroundTimestamp: Long? = null

    init {
        viewModelScope.launch {
            try {
                processRecurringRulesUseCase.invoke()
                preferenceManager.clearRecurringLastFailure()
            } catch (e: Exception) {
                Log.e("RootViewModel", "Recurring processing failed", e)
                val message = e.message?.take(200)?.ifBlank { null }
                    ?: e::class.simpleName
                    ?: "unknown recurring processing error"
                preferenceManager.setRecurringLastFailure(message)
            }
        }
        
        viewModelScope.launch {
            isOnboardingCompleted.collect { completed ->
                if (completed == true) {
                    refreshLockState()
                }
            }
        }
        
        refreshLockState()
    }

    fun appEnteredBackground() {
        backgroundTimestamp = System.currentTimeMillis()
    }

    fun appEnteredForeground() {
        val bgTime = backgroundTimestamp
        if (bgTime != null) {
            val backgroundDurationMs = System.currentTimeMillis() - bgTime
            val timeoutMs = appLockTimeoutMinutes.value * 60_000L
            if (backgroundDurationMs >= timeoutMs) {
                _requiresAppUnlock.value = true
            }
        }
        backgroundTimestamp = null
        refreshLockState()
    }

    fun refreshLockState() {
        viewModelScope.launch {
            if (!appLockEnabled.value) {
                _requiresAppUnlock.value = false
                return@launch
            }
            val lastUnlock = preferenceManager.lastUnlockEpochMs.first()
            val timeoutMs = appLockTimeoutMinutes.value * 60_000L
            // If we've been gone too long or never unlocked
            if (lastUnlock == null || (System.currentTimeMillis() - lastUnlock) >= timeoutMs) {
                _requiresAppUnlock.value = true
            }
        }
    }

    fun markAppUnlocked() {
        viewModelScope.launch {
            preferenceManager.setLastUnlockEpochMs(System.currentTimeMillis())
            _requiresAppUnlock.value = false
        }
    }

    fun onWaveEditTriggered(id: Long) {
        _waveEditRequestId.value = id
    }

    fun clearWaveEditRequest() {
        _waveEditRequestId.value = null
    }

    fun setBottomBarVisible(visible: Boolean) {
        _isBottomBarVisible.value = visible
    }
}
