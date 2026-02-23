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

    fun refreshLockState() {
        viewModelScope.launch {
            if (!appLockEnabled.value) {
                _requiresAppUnlock.value = false
                return@launch
            }
            val lastUnlock = preferenceManager.lastUnlockEpochMs.first()
            val timeoutMs = appLockTimeoutMinutes.value * 60_000L
            _requiresAppUnlock.value = lastUnlock == null || (System.currentTimeMillis() - lastUnlock) >= timeoutMs
        }
    }

    fun markAppUnlocked() {
        viewModelScope.launch {
            preferenceManager.setLastUnlockEpochMs(System.currentTimeMillis())
            _requiresAppUnlock.value = false
        }
    }
}
