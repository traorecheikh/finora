package com.finora.app.domain.model

enum class SuggestionAction {
    AUTO_PREFILL,
    ASK_CONFIRMATION,
    NO_GUESS
}

object ConfidencePolicy {
    const val HIGH_CONFIDENCE_THRESHOLD = 85
    const val ASK_CONFIDENCE_THRESHOLD = 60

    fun decide(confidencePercent: Int): SuggestionAction = when {
        confidencePercent >= HIGH_CONFIDENCE_THRESHOLD -> SuggestionAction.AUTO_PREFILL
        confidencePercent >= ASK_CONFIDENCE_THRESHOLD -> SuggestionAction.ASK_CONFIRMATION
        else -> SuggestionAction.NO_GUESS
    }
}
