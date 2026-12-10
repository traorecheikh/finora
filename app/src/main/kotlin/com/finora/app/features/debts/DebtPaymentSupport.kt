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

    /** [occurredAt]: when the money moved (the date picked in the payment page), now by default. */
    suspend fun record(debt: Debt, amount: Long, occurredAt: Long = System.currentTimeMillis()): DebtPaymentEvent {
        if (amount <= 0L) return DebtPaymentEvent.Message("Montant invalide")
        // Filed under "Remboursement" (not "Sans catégorie") so the payment reads right in Opérations
        // and Bilan; falls back to the default category if the user deleted or renamed it.
        val categoryId = debt.categoryId ?: resolveDefaultCategoryIdUseCase("Remboursement")
        val result = debtRepository.recordPayment(
            debtId = debt.id,
            requestedAmount = amount,
            categoryId = categoryId,
            occurredAt = occurredAt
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
