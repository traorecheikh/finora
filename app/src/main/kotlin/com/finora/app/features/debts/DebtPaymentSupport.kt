package com.finora.app.features.debts

import com.finora.app.domain.model.Debt
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import javax.inject.Inject

/** Outcome shown to the user after a manual payment. */
sealed interface DebtPaymentEvent {
    data class Recorded(val applied: Long, val remaining: Long, val completed: Boolean, val capped: Boolean) : DebtPaymentEvent
    data class Message(val text: String) : DebtPaymentEvent
}

/** Validation of an amount typed in the payment dialog, before submitting. */
sealed interface DebtPaymentCheck {
    data object Ok : DebtPaymentCheck
    data object Invalid : DebtPaymentCheck
    /** Above what is still due; it will be capped at [remaining]. */
    data class AboveRemaining(val remaining: Long) : DebtPaymentCheck
}

/** Shared by the debts list and the debt detail screens. */
class DebtPaymentSupport @Inject constructor(
    private val debtRepository: DebtRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
) {
    fun check(debt: Debt, amount: Long): DebtPaymentCheck = when {
        amount <= 0L -> DebtPaymentCheck.Invalid
        amount > debt.remainingAmount -> DebtPaymentCheck.AboveRemaining(debt.remainingAmount)
        else -> DebtPaymentCheck.Ok
    }

    suspend fun record(debt: Debt, amount: Long): DebtPaymentEvent {
        if (amount <= 0L) return DebtPaymentEvent.Message("Montant invalide")
        val categoryId = debt.categoryId ?: resolveDefaultCategoryIdUseCase()
        val result = debtRepository.recordPayment(
            debtId = debt.id,
            requestedAmount = amount,
            categoryId = categoryId,
            occurredAt = System.currentTimeMillis()
        ) ?: return DebtPaymentEvent.Message("Dette déjà soldée")
        return DebtPaymentEvent.Recorded(
            applied = result.appliedAmount,
            remaining = result.remainingAfter,
            completed = result.completed,
            capped = result.capped
        )
    }

    companion object {
        /** Short French text for a [DebtPaymentEvent.Recorded]. */
        fun messageFor(event: DebtPaymentEvent.Recorded): String = when {
            event.completed && event.capped -> "Plafonné au reste dû. Dette soldée"
            event.completed -> "Dette soldée"
            event.capped -> "Montant plafonné au reste dû"
            else -> "Paiement enregistré"
        }
    }
}
