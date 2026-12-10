package com.finora.app.features.wave

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.WaveSuggestionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the last accept/ignore did, so the UI can offer "Annuler". */
data class WaveUndoToken(
    val kind: Kind,
    val handled: List<WaveHandleResult.Done>
) {
    enum class Kind { ACCEPTED, IGNORED }
    val count: Int get() = handled.size
}

sealed interface WaveInboxEvent {
    /** Show a snackbar with [message] and an "Annuler" action calling [WaveInboxViewModel.undo]. */
    data class Handled(val message: String, val token: WaveUndoToken) : WaveInboxEvent
    data class Message(val text: String) : WaveInboxEvent
}

@HiltViewModel
class WaveInboxViewModel @Inject constructor(
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val waveBookingService: WaveBookingService
) : ViewModel() {

    val pendingSuggestions: StateFlow<List<WaveSuggestion>> = waveSuggestionRepository.getPending()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /** Ids currently being processed; disable their buttons in the UI. */
    private val _inFlightIds = MutableStateFlow<Set<Long>>(emptySet())
    val inFlightIds: StateFlow<Set<Long>> = _inFlightIds.asStateFlow()

    private val _lastUndo = MutableStateFlow<WaveUndoToken?>(null)
    /** Last undoable action (null when nothing to undo). */
    val lastUndo: StateFlow<WaveUndoToken?> = _lastUndo.asStateFlow()

    private val _events = MutableSharedFlow<WaveInboxEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<WaveInboxEvent> = _events.asSharedFlow()

    /** Amount that will be booked for [suggestion] (amount + fee for expenses). */
    fun bookedAmountFor(suggestion: WaveSuggestion): Long = WaveAmounts.bookedAmount(suggestion)

    fun accept(suggestionId: Long) {
        if (!markInFlight(suggestionId)) return
        viewModelScope.launch {
            try {
                when (val result = waveBookingService.accept(suggestionId)) {
                    is WaveHandleResult.Done -> publishUndo(WaveUndoToken(WaveUndoToken.Kind.ACCEPTED, listOf(result)), "Opération ajoutée")
                    WaveHandleResult.AlreadyHandled -> _events.emit(WaveInboxEvent.Message("Déjà traitée"))
                }
            } finally {
                clearInFlight(suggestionId)
            }
        }
    }

    fun ignore(suggestionId: Long) {
        if (!markInFlight(suggestionId)) return
        viewModelScope.launch {
            try {
                when (val result = waveBookingService.ignore(suggestionId)) {
                    is WaveHandleResult.Done -> publishUndo(WaveUndoToken(WaveUndoToken.Kind.IGNORED, listOf(result)), "Opération ignorée")
                    WaveHandleResult.AlreadyHandled -> _events.emit(WaveInboxEvent.Message("Déjà traitée"))
                }
            } finally {
                clearInFlight(suggestionId)
            }
        }
    }

    fun ignoreAll() {
        val ids = pendingSuggestions.value.map { it.id }
        viewModelScope.launch {
            val done = ids.mapNotNull { id ->
                if (!markInFlight(id)) return@mapNotNull null
                try {
                    waveBookingService.ignore(id) as? WaveHandleResult.Done
                } finally {
                    clearInFlight(id)
                }
            }
            if (done.isNotEmpty()) {
                publishUndo(WaveUndoToken(WaveUndoToken.Kind.IGNORED, done), (if (done.size == 1) "1 opération ignorée" else "${done.size} opérations ignorées"))
            }
        }
    }

    fun acceptAll() {
        val ids = pendingSuggestions.value.map { it.id }
        viewModelScope.launch {
            // Sequential on purpose: each accept is an atomic pending -> accepted transition.
            val done = ids.mapNotNull { id ->
                if (!markInFlight(id)) return@mapNotNull null
                try {
                    waveBookingService.accept(id) as? WaveHandleResult.Done
                } finally {
                    clearInFlight(id)
                }
            }
            if (done.isNotEmpty()) {
                publishUndo(WaveUndoToken(WaveUndoToken.Kind.ACCEPTED, done), (if (done.size == 1) "1 opération ajoutée" else "${done.size} opérations ajoutées"))
            }
        }
    }

    /** Undo the last accept/ignore: suggestions back to pending, booked transactions removed. */
    fun undo(token: WaveUndoToken? = _lastUndo.value) {
        token ?: return
        _lastUndo.value = null
        viewModelScope.launch {
            token.handled.forEach { waveBookingService.undo(it) }
        }
    }

    fun clearUndo() {
        _lastUndo.value = null
    }

    fun simulateWaveSuggestion() {
        viewModelScope.launch {
            waveSuggestionRepository.insert(
                WaveSuggestion(
                    amount = 5000,
                    type = com.finora.app.domain.model.TransactionType.EXPENSE,
                    counterparty = "Burger King Almadies",
                    fee = 100,
                    rawText = "Paiement de 5000F à Burger King Almadies réussi. Nouveau solde: 15400F.",
                    detectedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun publishUndo(token: WaveUndoToken, message: String) {
        _lastUndo.value = token
        _events.emit(WaveInboxEvent.Handled(message, token))
    }

    private fun markInFlight(id: Long): Boolean {
        var added = false
        _inFlightIds.update { current ->
            added = id !in current
            if (added) current + id else current
        }
        return added
    }

    private fun clearInFlight(id: Long) {
        _inFlightIds.update { it - id }
    }
}
