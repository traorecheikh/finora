package com.finora.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfidencePolicyTest {

    @Test
    fun `decide returns no_guess below 60`() {
        assertEquals(SuggestionAction.NO_GUESS, ConfidencePolicy.decide(59))
    }

    @Test
    fun `decide asks at exactly 60`() {
        assertEquals(SuggestionAction.ASK_CONFIRMATION, ConfidencePolicy.decide(60))
    }

    @Test
    fun `decide auto_prefill at exactly 85`() {
        assertEquals(SuggestionAction.AUTO_PREFILL, ConfidencePolicy.decide(85))
    }
}
