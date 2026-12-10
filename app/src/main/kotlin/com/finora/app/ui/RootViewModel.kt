package com.finora.app.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.security.DeviceSecurity
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import com.finora.app.ui.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * Single source of truth for the app lock.
 * - [Unknown]: preferences not read yet. The UI must not compose financial content.
 * - [Locked]: the user must authenticate. The UI must not compose financial content.
 * - [Unlocked]: content may be shown.
 */
enum class AppLockState { Unknown, Locked, Unlocked }

@HiltViewModel
class RootViewModel @Inject constructor(
    private val preferenceManager: PreferenceManager,
    private val processRecurringRulesUseCase: ProcessRecurringRulesUseCase,
    private val createSnapshotUseCase: com.finora.app.domain.usecase.backup.CreateSnapshotUseCase,
    private val deviceSecurity: DeviceSecurity,
    private val waveSuggestionRepository: com.finora.app.domain.repository.WaveSuggestionRepository,
    private val categoryRepository: com.finora.app.domain.repository.CategoryRepository,
    private val goalRepository: com.finora.app.domain.repository.GoalRepository,
    private val transactionRepository: com.finora.app.domain.repository.TransactionRepository,
) : ViewModel() {

    val isOnboardingCompleted: StateFlow<Boolean?> = preferenceManager.isOnboardingCompleted
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val isDarkMode: StateFlow<Boolean> = preferenceManager.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** "system", "light" or "dark"; starts on "system" so the first frame matches the phone. */
    val themeMode: StateFlow<String> = preferenceManager.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.finora.app.data.local.datastore.THEME_SYSTEM)

    /**
     * Whether the window must be FLAG_SECURE (hidden in Recents / screenshots).
     * Eagerly collected so it always reflects the stored preference.
     */
    private val _lockState = MutableStateFlow(AppLockState.Unknown)
    val lockState: StateFlow<AppLockState> = _lockState.asStateFlow()

    /** Kept for RootScreen compatibility: true only when the user must authenticate. */
    val requiresAppUnlock: StateFlow<Boolean> = _lockState
        .map { it == AppLockState.Locked }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** True when the lock is enabled but the device has no PIN/pattern/password: the app lets the user in. */
    private val _lockUnavailableOnDevice = MutableStateFlow(false)
    val lockUnavailableOnDevice: StateFlow<Boolean> = _lockUnavailableOnDevice.asStateFlow()

    /**
     * FLAG_SECURE follows the lock as the user sees it in Réglages: on only when the lock is
     * enabled and the phone can actually enforce it (it has a PIN, pattern or password).
     * Starts true, so nothing leaks before the decision is known.
     */
    val secureWindow: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        preferenceManager.appLockEnabled,
        _lockUnavailableOnDevice,
    ) { enabled, unavailable -> enabled && !unavailable }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** "Masquer les montants": provided once as LocalAmountsHidden so every MoneyText obeys. */
    val amountsHidden: StateFlow<Boolean> = preferenceManager.isBalanceVisible
        .map { !it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isBottomBarVisible = MutableStateFlow(true)
    val isBottomBarVisible: StateFlow<Boolean> = _isBottomBarVisible.asStateFlow()

    private val _waveEditRequestId = MutableStateFlow<Long?>(null)
    val waveEditRequestId: StateFlow<Long?> = _waveEditRequestId.asStateFlow()

    private val _deeplinkTarget = MutableStateFlow<Screen?>(null)
    val deeplinkTarget: StateFlow<Screen?> = _deeplinkTarget.asStateFlow()

    private val lockMutex = Mutex()
    private var backgroundTimestamp: Long? = null

    init {
        // A goal the balance covers is closed for good ("Atteint"), with its amount kept aside:
        // a later purchase must not send it back to 0. One place, while the app is open.
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(goalRepository.getAllGoals(), transactionRepository.observeBalance()) { goals, balance ->
                com.finora.app.features.goals.GoalAllocation.toClose(goals, balance)
            }.collect { reached -> reached.forEach { runCatching { goalRepository.updateGoal(it) } } }
        }
        // Older installs created "Solde Initial"; French sentence case is "Solde initial".
        viewModelScope.launch {
            runCatching {
                categoryRepository.getAllCategories().first()
                    .filter { it.name == "Solde Initial" }
                    .forEach { categoryRepository.updateCategory(it.copy(name = "Solde initial")) }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
        viewModelScope.launch {
            try {
                processRecurringRulesUseCase.invoke()
                preferenceManager.clearRecurringLastFailure()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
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
                    tryAutoSnapshot()
                }
                evaluateLock(cameFromBackgroundMs = null)
            }
        }
    }

    private fun tryAutoSnapshot() {
        viewModelScope.launch {
            val enabled = preferenceManager.autoSnapshotEnabled.first()
            if (!enabled) return@launch

            val lastBackup = preferenceManager.lastBackupEpochMs.first()
            val twentyFourHoursMs = 24 * 60 * 60 * 1000L

            if (lastBackup == null || (System.currentTimeMillis() - lastBackup) > twentyFourHoursMs) {
                createSnapshotUseCase().onFailure { Log.w("RootViewModel", "Auto snapshot failed", it) }
            }
        }
    }

    fun appEnteredBackground() {
        val now = System.currentTimeMillis()
        backgroundTimestamp = now
        viewModelScope.launch {
            // Remember when the user was last seen with the app unlocked, so the timeout
            // also applies across process death.
            if (_lockState.value == AppLockState.Unlocked) {
                preferenceManager.setLastUnlockEpochMs(now)
            }
        }
    }

    fun appEnteredForeground() {
        val bgTime = backgroundTimestamp
        backgroundTimestamp = null
        // Hide content synchronously until the lock is re-evaluated, so the first frame
        // after returning from background never shows balances while the check is pending.
        if (bgTime != null && _lockState.value == AppLockState.Unlocked) {
            _lockState.value = AppLockState.Unknown
        }
        viewModelScope.launch { evaluateLock(cameFromBackgroundMs = bgTime) }
    }

    /** Re-reads the lock preferences (e.g. after the user changed them in settings). */
    fun refreshLockState() {
        viewModelScope.launch { evaluateLock(cameFromBackgroundMs = null) }
    }

    private suspend fun evaluateLock(cameFromBackgroundMs: Long?) = lockMutex.withLock {
        val onboardingDone = preferenceManager.isOnboardingCompleted.first()
        val enabled = preferenceManager.appLockEnabled.first()
        if (!onboardingDone || !enabled) {
            _lockUnavailableOnDevice.value = false
            _lockState.value = AppLockState.Unlocked
            if (!onboardingDone) {
                // Do not lock the user out right after finishing onboarding.
                preferenceManager.setLastUnlockEpochMs(System.currentTimeMillis())
            }
            return@withLock
        }
        if (!deviceSecurity.isDeviceSecure()) {
            // No PIN/pattern/password: biometric/credential auth is impossible.
            // Never lock the user out of their own data; surface it so settings can explain.
            _lockUnavailableOnDevice.value = true
            _lockState.value = AppLockState.Unlocked
            return@withLock
        }
        _lockUnavailableOnDevice.value = false
        if (_lockState.value == AppLockState.Locked) return@withLock

        val timeoutMs = preferenceManager.appLockTimeoutMinutes.first() * 60_000L
        val now = System.currentTimeMillis()
        val lastSeen = cameFromBackgroundMs ?: preferenceManager.lastUnlockEpochMs.first()
        val expired = when {
            // Returning from background within this process: compare against the time we left.
            cameFromBackgroundMs != null -> now - cameFromBackgroundMs >= timeoutMs
            // Session already unlocked in this process: stay unlocked.
            _lockState.value == AppLockState.Unlocked -> false
            // Cold start: never unlocked, or last seen too long ago.
            else -> lastSeen == null || now - lastSeen >= timeoutMs
        }
        _lockState.value = if (expired) AppLockState.Locked else AppLockState.Unlocked
    }

    fun markAppUnlocked() {
        viewModelScope.launch {
            preferenceManager.setLastUnlockEpochMs(System.currentTimeMillis())
            lockMutex.withLock { _lockState.value = AppLockState.Unlocked }
        }
    }

    /** Accepts the request only for an existing, still pending Wave suggestion (intent extras are untrusted). */
    fun onWaveEditTriggered(id: Long) {
        if (id <= 0L) return
        viewModelScope.launch {
            val suggestion = runCatching { waveSuggestionRepository.getById(id) }.getOrNull()
            if (suggestion != null && suggestion.status == "pending") {
                _waveEditRequestId.value = id
            }
        }
    }

    fun clearWaveEditRequest() {
        _waveEditRequestId.value = null
    }

    fun onDeepLink(route: Screen) {
        _deeplinkTarget.value = route
    }

    fun clearDeepLink() {
        _deeplinkTarget.value = null
    }

    fun setBottomBarVisible(visible: Boolean) {
        _isBottomBarVisible.value = visible
    }
}
