package com.finora.app.features.migration

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.finora.app.core.util.MoneyAmount
import com.finora.app.core.util.MoneyAmountSerializer
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

sealed class MigrationState {
    object Idle : MigrationState()
    object Processing : MigrationState()
    object Success : MigrationState()
    data class Error(val message: String) : MigrationState()
}

@HiltViewModel
class MigrationViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceManager: PreferenceManager,
    private val database: FinoraDatabase
) : ViewModel() {

    private val _state = MutableStateFlow<MigrationState>(MigrationState.Idle)
    val state: StateFlow<MigrationState> = _state

    private val json = Json { ignoreUnknownKeys = true }

    fun migrate(fileUri: Uri, password: String) {
        viewModelScope.launch {
            _state.value = MigrationState.Processing
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(fileUri)?.use { it.readBytes() }
                } ?: throw Exception("Impossible de lire le fichier")

                if (bytes.size < 16) throw Exception("Fichier invalide")

                val iv = bytes.sliceArray(0 until 16)
                val ciphertext = bytes.sliceArray(16 until bytes.size)

                // 1. Key Derivation (SHA-256)
                val md = MessageDigest.getInstance("SHA-256")
                val keyBytes = md.digest(password.toByteArray(Charsets.UTF_8))
                val secretKey = SecretKeySpec(keyBytes, "AES")

                // 2. Decryption (AES-CTR/NoPadding)
                val cipher = Cipher.getInstance("AES/CTR/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secretKey, IvParameterSpec(iv))
                val decryptedBytes = cipher.doFinal(ciphertext)
                
                val decryptedString = String(decryptedBytes, Charsets.UTF_8)
                    .trimEnd('\u0000')
                    .trim()
                if (!decryptedString.startsWith("{") || !decryptedString.endsWith("}")) {
                    throw Exception("Sauvegarde invalide ou mot de passe incorrect.")
                }

                val backup = json.decodeFromString<KoalaBackup>(decryptedString)
                
                performMigration(backup)
                
                preferenceManager.setOnboardingCompleted(true)
                
                _state.value = MigrationState.Success
            } catch (e: Exception) {
                Log.e("Migration", "Failed", e)
                _state.value = MigrationState.Error(e.message ?: "Une erreur inconnue est survenue")
            }
        }
    }

    private suspend fun performMigration(backup: KoalaBackup) = withContext(Dispatchers.IO) {
        database.withTransaction {
            clearExistingData()
            val categoryMap = mutableMapOf<String, Long>()

            // Default category required by add/import flows
            val defaultCategoryId = database.categoryDao().insertCategory(
                Category(
                    name = "Sans catégorie",
                    icon = null,
                    color = null
                )
            )
            if (defaultCategoryId <= 0) {
                error("Impossible de créer la catégorie par défaut")
            }

            // 1. Categories
            backup.boxes.categoryBox.forEach { kCat ->
                val newCategory = Category(
                    name = kCat.name,
                    icon = normalizeCategoryIconPath(kCat.icon),
                    color = kCat.colorValue?.toInt()
                )
                val insertedId = database.categoryDao().insertCategory(newCategory)
                categoryMap[kCat.id] = if (insertedId > 0) insertedId else defaultCategoryId
            }

            // 2. Jobs -> RecurringRules
            backup.boxes.jobBox.forEach { job ->
                val rule = RecurringRule(
                    label = job.name,
                    type = TransactionType.INCOME,
                    amountPositive = job.amount,
                    cadence = Cadence.MONTHLY,
                    nextDate = System.currentTimeMillis(),
                    isActive = job.isActive
                )
                database.recurringRuleDao().insertRule(rule)
            }

            // 3. Transactions
            backup.boxes.transactionBox.forEach { tx ->
                val mappedCategoryId = tx.categoryId?.let { categoryMap[it] } ?: defaultCategoryId
                val timestamp = parseKoalaDateToEpochMillis(tx.date)
                if (timestamp == null) {
                    Log.w("Migration", "Transaction ignorée: date invalide '${tx.date}'")
                    return@forEach
                }

                val type = when (tx.type.trim().lowercase()) {
                    "income", "revenu" -> TransactionType.INCOME
                    else -> TransactionType.EXPENSE
                }

                val newTx = Transaction(
                    occurredAt = timestamp,
                    amountPositive = tx.amount,
                    type = type,
                    categoryId = mappedCategoryId,
                    note = tx.description,
                    source = "import_koala"
                )
                database.transactionDao().insertTransaction(newTx)
            }

            // 4. Goals
            backup.boxes.financialGoalBox.forEach { goal ->
                val newGoal = Goal(
                    name = goal.title,
                    targetAmount = goal.targetAmount,
                    currentAmount = goal.currentAmount
                )
                database.goalDao().insertGoal(newGoal)
            }
        }
    }

    private suspend fun clearExistingData() {
        database.transactionDao().deleteAllTransactions()
        database.recurringRuleDao().deleteAllRules()
        database.goalDao().deleteAllGoals()
        database.budgetDao().deleteAllBudgets()
        database.categoryDao().deleteAllCategories()
    }

    private fun normalizeCategoryIconPath(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val raw = value.trim()
        if (raw.contains("/")) return raw
        return if (raw.endsWith(".png")) "icons/$raw" else "icons/$raw.png"
    }

    private fun parseKoalaDateToEpochMillis(value: String): Long? {
        val raw = value.trim()
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(raw).toInstant(ZoneOffset.UTC).toEpochMilli() }
            .recoverCatching {
                LocalDate.parse(raw).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
            .getOrNull()
    }
}

@Serializable
data class KoalaBackup(val boxes: KoalaBoxes)

@Serializable
data class KoalaBoxes(
    val categoryBox: List<KoalaCategory> = emptyList(),
    val transactionBox: List<KoalaTransaction> = emptyList(),
    val jobBox: List<KoalaJob> = emptyList(),
    val financialGoalBox: List<KoalaGoal> = emptyList()
)

@Serializable
data class KoalaCategory(
    val id: String,
    val name: String,
    val icon: String,
    val colorValue: Long? = null
)

@Serializable
data class KoalaTransaction(
    @Serializable(with = MoneyAmountSerializer::class)
    val amount: MoneyAmount,
    val description: String? = null,
    val date: String,
    val type: String,
    val categoryId: String? = null
)

@Serializable
data class KoalaJob(
    val name: String,
    @Serializable(with = MoneyAmountSerializer::class)
    val amount: MoneyAmount,
    val isActive: Boolean
)

@Serializable
data class KoalaGoal(
    val title: String,
    @Serializable(with = MoneyAmountSerializer::class)
    val targetAmount: MoneyAmount,
    @Serializable(with = MoneyAmountSerializer::class)
    val currentAmount: MoneyAmount = 0L
)
