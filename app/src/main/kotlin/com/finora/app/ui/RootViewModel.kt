package com.finora.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    init {
        viewModelScope.launch {
            try {
                processRecurringRulesUseCase.invoke()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
