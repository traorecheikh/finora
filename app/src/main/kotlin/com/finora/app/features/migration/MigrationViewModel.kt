package com.finora.app.features.migration

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.*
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
import java.time.LocalDateTime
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
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository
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
                
                var decryptedString = String(decryptedBytes, Charsets.UTF_8)
                val lastBrace = decryptedString.lastIndexOf('}')
                if (lastBrace != -1) {
                    decryptedString = decryptedString.substring(0, lastBrace + 1)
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
        val categoryMap = mutableMapOf<String, Long>()
        
        // Default "Autre"
        val defaultCatId = categoryRepository.insertCategory(Category(name = "Autre", icon = "other", color = -1))

        // 1. Categories
        backup.boxes.categoryBox.forEach { kCat ->
            val newCategory = Category(
                name = kCat.name,
                icon = kCat.icon,
                color = kCat.colorValue?.toInt()
            )
            val id = categoryRepository.insertCategory(newCategory)
            categoryMap[kCat.id] = id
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
            recurringRuleRepository.insertRecurringRule(rule)
        }

        // 3. Transactions
        backup.boxes.transactionBox.forEach { tx ->
            val catId = if (tx.categoryId != null) categoryMap[tx.categoryId] else defaultCatId
            val finalCatId = catId ?: defaultCatId

            val timestamp = try {
                LocalDateTime.parse(tx.date).toInstant(ZoneOffset.UTC).toEpochMilli()
            } catch (e: Exception) {
                System.currentTimeMillis()
            }

            val type = if (tx.type == "income") TransactionType.INCOME else TransactionType.EXPENSE

            val newTx = Transaction(
                occurredAt = timestamp,
                amountPositive = tx.amount,
                type = type,
                categoryId = finalCatId,
                note = tx.description,
                source = "import_koala"
            )
            transactionRepository.insertTransaction(newTx)
        }
        
        // 4. Goals
        backup.boxes.financialGoalBox.forEach { goal ->
             val newGoal = Goal(
                 name = goal.title,
                 targetAmount = goal.targetAmount,
                 currentAmount = goal.currentAmount
             )
             goalRepository.insertGoal(newGoal)
        }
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
    val amount: Double,
    val description: String? = null,
    val date: String,
    val type: String,
    val categoryId: String? = null
)

@Serializable
data class KoalaJob(
    val name: String,
    val amount: Double,
    val isActive: Boolean
)

@Serializable
data class KoalaGoal(
    val title: String,
    val targetAmount: Double,
    val currentAmount: Double = 0.0
)
