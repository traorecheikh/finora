package com.finora.app.features.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.Insight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val generateInsightsUseCase: GenerateInsightsUseCase
) : ViewModel() {

    // For demo purposes, we can mock some data if the usecase returns empty
    val insights: StateFlow<List<Insight>> = generateInsightsUseCase()
        .map { list ->
            if (list.isEmpty()) {
                listOf(
                    Insight(
                        id = "1",
                        kind = "saving",
                        title = "Réduire les frais bancaires",
                        action = "Vérifiez vos abonnements mensuels.",
                        expectedImpact = 5000.0,
                        confidence = 0.8,
                        urgency = "Moyenne"
                    ),
                    Insight(
                        id = "2",
                        kind = "budget",
                        title = "Dépassement Alimentation",
                        action = "Vous avez dépensé 15% de plus que prévu.",
                        expectedImpact = 12000.0,
                        confidence = 0.9,
                        urgency = "Haute"
                    )
                )
            } else list
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
}
