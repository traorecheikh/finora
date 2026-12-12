package com.finora.app.features.recurring

import com.finora.app.core.platform.ioDispatcher

import com.finora.app.core.compat.currentTimeMillis

import kotlinx.coroutines.flow.receiveAsFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.PromotionEvent
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.toPromotionEventsJson
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.finora.app.core.time.ChronoUnit

class RecurringRulesViewModel(
    private val repository: RecurringRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val preferenceManager: com.finora.app.data.local.datastore.PreferenceManager,
) : ViewModel() {
    /** Raised after each successful save; the screen plays the success haptic then. */
    val saveSignal = com.finora.app.core.ui.SaveSignal()

    /** What the screen tells the person after an action (with "Annuler" for a delete). */
    sealed interface RuleEvent {
        data class Deleted(val rule: RecurringRule) : RuleEvent
        data class Message(val text: String) : RuleEvent
    }
    private val _ruleEvents = kotlinx.coroutines.channels.Channel<RuleEvent>(kotlinx.coroutines.channels.Channel.BUFFERED)
    val ruleEvents = _ruleEvents.receiveAsFlow()

    /** Puts a just-deleted rule back, same id and schedule. */
    fun restoreRule(rule: RecurringRule) {
        viewModelScope.launch { repository.insertRecurringRule(rule) }
    }


    /** Day of the month the salary arrives, to pre-fill "Prochain versement" for a salary. */
    val payday: StateFlow<Int> = preferenceManager.paydayDay
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    val rules: StateFlow<List<RecurringRule>> = repository.getAllRecurringRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<com.finora.app.domain.model.Category>> = categoryRepository.getAllCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addRule(
        label: String,
        type: TransactionType,
        amount: Long,
        cadence: Cadence,
        categoryId: Long? = null,
        echeanceDate: Long? = null,
        hypothesisAnnualGrowthRatePct: Double? = null,
        promotionEvents: List<PromotionEvent> = emptyList(),
        startDate: LocalDate? = null,
        debtId: Long? = null,
        /** Day of month the schedule keeps (31 = last day); default: [startDate]'s. */
        anchorDay: Int? = null
    ): kotlinx.coroutines.Deferred<Long> {
        val zoneId = ZoneId.systemDefault()
        val resolvedDate = startDate ?: LocalDate.now(zoneId)
        val nextDate = resolvedDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val deferred = viewModelScope.async {
            FinanceDebugLogger.logCalc(
                "recurring.vm.addRule",
                linkedMapOf(
                    "label" to label,
                    "type" to type,
                    "amount" to amount,
                    "cadence" to cadence.key,
                    "categoryId" to categoryId,
                    "nextDate" to Instant.ofEpochMilli(nextDate).atZone(zoneId).toLocalDate(),
                    "echeanceDate" to echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() },
                    "growthPct" to hypothesisAnnualGrowthRatePct,
                    "promotionCount" to promotionEvents.size,
                    "debtId" to debtId
                ),
                force = true
            )
            val id = repository.insertRecurringRuleAndGetId(
                RecurringRule(
                    label = label,
                    type = type,
                    amountPositive = amount,
                    cadence = cadence,
                    nextDate = nextDate,
                    echeanceDate = echeanceDate,
                    hypothesisAnnualGrowthRatePct = hypothesisAnnualGrowthRatePct,
                    promotionEventsJson = promotionEvents.toPromotionEventsJson(),
                    // No category picked: file it by its name ("Loyer" → Logement) so the list
                    // shows the right tile; keep none when the name says nothing.
                    categoryId = categoryId ?: resolveDefaultCategoryIdUseCase(label)
                        .takeIf { it != resolveDefaultCategoryIdUseCase() },
                    isActive = true,
                    debtId = debtId,
                    anchorDay = anchorDay ?: resolvedDate.dayOfMonth
                )
            )
            saveSignal.saved()
            id
        }
        return deferred
    }

    fun toggleRule(rule: RecurringRule) {
        viewModelScope.launch {
            FinanceDebugLogger.logCalc(
                "recurring.vm.toggleRule",
                linkedMapOf(
                    "id" to rule.id,
                    "label" to rule.label,
                    "fromActive" to rule.isActive,
                    "toActive" to !rule.isActive,
                    "amount" to rule.amountPositive,
                    "type" to rule.type,
                    "cadence" to rule.cadence.key,
                    "nextDate" to Instant.ofEpochMilli(rule.nextDate).atZone(ZoneId.systemDefault()).toLocalDate()
                ),
                force = true
            )
            repository.insertRecurringRule(rule.copy(isActive = !rule.isActive))
            _ruleEvents.trySend(RuleEvent.Message(if (rule.isActive) "« ${rule.label} » mis en pause" else "« ${rule.label} » repris"))
        }
    }

    fun deleteRule(rule: RecurringRule) {
        viewModelScope.launch {
            FinanceDebugLogger.logCalc(
                "recurring.vm.deleteRule",
                linkedMapOf(
                    "id" to rule.id,
                    "label" to rule.label,
                    "type" to rule.type,
                    "amount" to rule.amountPositive,
                    "cadence" to rule.cadence.key,
                    "nextDate" to Instant.ofEpochMilli(rule.nextDate).atZone(ZoneId.systemDefault()).toLocalDate(),
                    "isActive" to rule.isActive
                ),
                force = true
            )
            repository.deleteRecurringRule(rule)
            _ruleEvents.trySend(RuleEvent.Deleted(rule))
        }
    }

    fun updateRule(rule: RecurringRule) {
        viewModelScope.launch {
            FinanceDebugLogger.logCalc(
                "recurring.vm.updateRule",
                linkedMapOf(
                    "id" to rule.id,
                    "label" to rule.label,
                    "type" to rule.type,
                    "amount" to rule.amountPositive,
                    "cadence" to rule.cadence.key,
                    "nextDate" to Instant.ofEpochMilli(rule.nextDate).atZone(ZoneId.systemDefault()).toLocalDate(),
                    "categoryId" to rule.categoryId,
                    "isActive" to rule.isActive
                ),
                force = true
            )
            // Edits keep the stored anchor; a rule saved before the anchor existed gets one now.
            repository.insertRecurringRule(rule.copy(anchorDay = rule.effectiveAnchorDay()))
            saveSignal.saved()
        }
    }

    fun triggerRuleNow(rule: RecurringRule) {
        if (!rule.isActive) return
        viewModelScope.launch {
            withContext(ioDispatcher) {
                val zoneId = ZoneId.systemDefault()
                val now = currentTimeMillis()
                val today = LocalDate.now(zoneId)
                val startOfDay = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val endOfDay = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1
                val existing = transactionRepository.findSimilarTransaction(
                    startMs = startOfDay,
                    endMs = endOfDay,
                    amount = rule.amountPositive,
                    type = rule.type
                )
                val alreadyTriggeredTodayByThisRule = existing?.recurringRuleId == rule.id
                if (alreadyTriggeredTodayByThisRule) {
                    FinanceDebugLogger.logCalc(
                        "recurring.vm.triggerNow.skip",
                        linkedMapOf(
                            "id" to rule.id,
                            "label" to rule.label,
                            "today" to today,
                            "reason" to "already_triggered_today"
                        ),
                        force = true
                    )
                    return@withContext
                }

                val fallbackCategoryId = resolveDefaultCategoryIdUseCase()
                transactionRepository.insertTransaction(
                    Transaction(
                        occurredAt = now,
                        amountPositive = rule.amountPositive,
                        type = rule.type,
                        categoryId = rule.categoryId ?: fallbackCategoryId,
                        recurringRuleId = rule.id,
                        source = "recurring",
                        note = "Ajouté à la main"
                    )
                )

                val scheduledDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
                val baseDate = if (scheduledDate.isAfter(today)) scheduledDate else today
                val anchor = rule.effectiveAnchorDay(zoneId)
                var nextDate = rule.cadence.advance(baseDate, anchor)
                var guard = 0
                while (!nextDate.isAfter(today) && guard < 100) {
                    nextDate = rule.cadence.advance(nextDate, anchor)
                    guard++
                }
                repository.insertRecurringRule(
                    rule.copy(nextDate = nextDate.atStartOfDay(zoneId).toInstant().toEpochMilli(), anchorDay = anchor)
                )
                // Done for real: now the haptic and the receipt.
                saveSignal.saved()
                val what = if (rule.type == TransactionType.INCOME) "Revenu ajouté" else "Dépense ajoutée"
                _ruleEvents.trySend(RuleEvent.Message("$what · ${com.finora.app.core.ui.formatFcfaFrOf(rule.amountPositive)}"))
                FinanceDebugLogger.logCalc(
                    "recurring.vm.triggerNow.ok",
                    linkedMapOf(
                        "id" to rule.id,
                        "label" to rule.label,
                        "type" to rule.type,
                        "amount" to rule.amountPositive,
                        "today" to today,
                        "scheduledDateBefore" to scheduledDate,
                        "nextDateAfter" to nextDate,
                        "daysShift" to ChronoUnit.DAYS.between(scheduledDate, nextDate),
                        "usedFallbackCategory" to (rule.categoryId == null)
                    ),
                    force = true
                )
            }
        }
    }
}
