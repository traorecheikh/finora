package com.finora.app.features.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.RecurringRuleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class RecurringRulesViewModel @Inject constructor(
    private val repository: RecurringRuleRepository
) : ViewModel() {

    val rules: StateFlow<List<RecurringRule>> = repository.getAllRecurringRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addRule(label: String, type: TransactionType, amount: Double, cadence: Cadence, categoryId: Long? = null) {
        viewModelScope.launch {
            val nextDate = LocalDate.now(ZoneId.systemDefault()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            repository.insertRecurringRule(
                RecurringRule(label = label, type = type, amountPositive = amount, cadence = cadence, nextDate = nextDate, categoryId = categoryId, isActive = true)
            )
        }
    }

    fun toggleRule(rule: RecurringRule) {
        viewModelScope.launch { repository.insertRecurringRule(rule.copy(isActive = !rule.isActive)) }
    }

    fun deleteRule(rule: RecurringRule) {
        viewModelScope.launch { repository.deleteRecurringRule(rule) }
    }
}
