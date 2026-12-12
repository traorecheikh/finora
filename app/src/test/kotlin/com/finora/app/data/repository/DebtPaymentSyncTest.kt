package com.finora.app.data.repository

import com.finora.app.core.compat.currentTimeMillis

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Editing or deleting a debt payment in Opérations moves the debt's remaining amount. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class DebtPaymentSyncTest {
    private lateinit var db: FinoraDatabase
    private lateinit var tx: TransactionRepositoryImpl
    private lateinit var debts: DebtRepositoryImpl
    private var categoryId = 0L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinoraDatabase::class.java)
            .allowMainThreadQueries().build()
        tx = TransactionRepositoryImpl(db.transactionDao(), db.debtDao(), db.recurringRuleDao(), db)
        debts = DebtRepositoryImpl(db.debtDao(), db.transactionDao(), db.recurringRuleDao(), db)
        categoryId = db.categoryDao().insertCategory(Category(name = "Remboursement"))
    }

    @After fun tearDown() = db.close()

    private fun newDebt(original: Long = 100_000, remaining: Long = original, ruleId: Long? = null) = runBlocking {
        debts.insertDebt(
            Debt(label = "Awa", counterparty = "Awa", direction = DebtDirection.I_OWE, originalAmount = original,
                remainingAmount = remaining, createdAt = 0, recurringRuleId = ruleId)
        )
    }

    private fun debt(id: Long) = runBlocking { debts.getDebtById(id)!! }
    private fun row(id: Long) = runBlocking { tx.getTransactionById(id)!! }

    @Test fun editingPaymentAmountMovesRemaining() = runBlocking {
        val id = newDebt()
        val pay = debts.recordPayment(id, 30_000, categoryId, 1_000L)!!
        assertEquals(70_000L, debt(id).remainingAmount)

        tx.updateTransaction(row(pay.transactionId!!).copy(amountPositive = 45_000))
        assertEquals(55_000L, debt(id).remainingAmount)

        tx.updateTransaction(row(pay.transactionId!!).copy(amountPositive = 10_000))
        assertEquals(90_000L, debt(id).remainingAmount)
    }

    @Test fun editingNoteOnlyLeavesDebtAlone() = runBlocking {
        val id = newDebt()
        val pay = debts.recordPayment(id, 30_000, categoryId, 1_000L)!!
        tx.updateTransaction(row(pay.transactionId!!).copy(note = "Awa, espèces"))
        assertEquals(70_000L, debt(id).remainingAmount)
    }

    @Test fun deletingPaymentReopensSettledDebt() = runBlocking {
        val id = newDebt()
        val pay = debts.recordPayment(id, 100_000, categoryId, 1_000L)!!
        assertTrue(debt(id).isCompleted)

        val deleted = row(pay.transactionId!!)
        tx.deleteTransaction(deleted)
        assertEquals(100_000L, debt(id).remainingAmount)
        assertFalse(debt(id).isCompleted)

        // Undo puts the same row back: paid again.
        tx.insertTransaction(deleted)
        assertEquals(0L, debt(id).remainingAmount)
        assertTrue(debt(id).isCompleted)
    }

    @Test fun deleteByIdPutsAmountBack() = runBlocking {
        val id = newDebt()
        val pay = debts.recordPayment(id, 20_000, categoryId, 1_000L)!!
        tx.deleteTransactionById(pay.transactionId!!)
        assertEquals(100_000L, debt(id).remainingAmount)
    }

    @Test fun raisingPaymentPastRemainingClampsAndStopsRule() = runBlocking {
        val ruleId = db.recurringRuleDao().insertRuleAndGetId(
            RecurringRule(label = "Remboursement · Awa", type = TransactionType.EXPENSE, amountPositive = 10_000,
                cadence = Cadence.MONTHLY, nextDate = 0L, categoryId = categoryId)
        )
        val id = newDebt(original = 50_000, remaining = 40_000, ruleId = ruleId)
        // A rule occurrence is linked by its recurringRuleId, not by metadata.
        val occurrence = tx.insertTransactionAndGetId(
            Transaction(occurredAt = 5_000L, amountPositive = 10_000, type = TransactionType.EXPENSE,
                categoryId = categoryId, recurringRuleId = ruleId, source = "recurring")
        )
        assertEquals(30_000L, debt(id).remainingAmount)

        tx.updateTransaction(row(occurrence).copy(amountPositive = 90_000))
        assertEquals(0L, debt(id).remainingAmount)
        assertTrue(debt(id).isCompleted)
        assertFalse(db.recurringRuleDao().getRuleById(ruleId)!!.isActive)
    }

    @Test fun plainTransactionsDoNotTouchDebts() = runBlocking {
        val id = newDebt()
        val other = tx.insertTransactionAndGetId(
            Transaction(occurredAt = 1L, amountPositive = 5_000, type = TransactionType.EXPENSE, categoryId = categoryId)
        )
        tx.updateTransaction(row(other).copy(amountPositive = 6_000))
        tx.deleteTransactionById(other)
        assertEquals(100_000L, debt(id).remainingAmount)
    }

    @Test fun switchingWhoOwesFlipsPaymentsAndPlan() = runBlocking {
        val ruleId = db.recurringRuleDao().insertRuleAndGetId(
            RecurringRule(label = "Remboursement · Awa", type = TransactionType.EXPENSE, amountPositive = 10_000,
                cadence = Cadence.MONTHLY, nextDate = currentTimeMillis() + 86_400_000L * 40)
        )
        val id = newDebt(ruleId = ruleId)
        val pay = debts.recordPayment(id, 30_000, categoryId, 1_000L)!!
        assertEquals(TransactionType.EXPENSE, row(pay.transactionId!!).type)

        debts.updateDebt(id) { it.copy(direction = DebtDirection.THEY_OWE) }
        assertEquals(TransactionType.INCOME, row(pay.transactionId!!).type)
        assertEquals(TransactionType.INCOME, db.recurringRuleDao().getRuleById(ruleId)!!.type)
        assertEquals(70_000L, debt(id).remainingAmount)
    }

    @Test fun reopeningSettledDebtRestartsItsPlanWithoutCatchUp() = runBlocking {
        val ruleId = db.recurringRuleDao().insertRuleAndGetId(
            RecurringRule(label = "Remboursement · Awa", type = TransactionType.EXPENSE, amountPositive = 50_000,
                cadence = Cadence.MONTHLY, nextDate = 0L, anchorDay = 5)
        )
        val id = newDebt(ruleId = ruleId)
        val pay = debts.recordPayment(id, 100_000, categoryId, 1_000L)!!
        assertFalse(db.recurringRuleDao().getRuleById(ruleId)!!.isActive)

        tx.deleteTransaction(row(pay.transactionId!!))
        val rule = db.recurringRuleDao().getRuleById(ruleId)!!
        assertTrue(rule.isActive)
        assertTrue("next date is after today", rule.nextDate > currentTimeMillis())
    }
}
