package com.finora.app.ui

import androidx.lifecycle.ViewModel
import com.finora.app.data.local.datastore.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    preferenceManager: PreferenceManager
) : ViewModel() {

    val isOnboardingCompleted: StateFlow<Boolean?> = preferenceManager.isOnboardingCompleted
        .stateIn(
            scope = androidx.lifecycle.viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )
}
