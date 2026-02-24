package com.finora.app.domain.usecase.imports

import android.util.Log
import com.finora.app.core.util.MoneyAmount
import com.finora.app.core.util.MoneyAmountSerializer
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject

@Serializable
data class TransactionDto(
    val date: String,
    @Serializable(with = MoneyAmountSerializer::class)
    val amount: MoneyAmount,
    val type: String,
    val merchant: String? = null,
    val note: String? = null
)

data class ImportJsonSummary(
    val importedCount: Int,
    val skippedInvalidDateCount: Int,
    val skippedInvalidTypeCount: Int,
    val skippedDuplicateCount: Int = 0
)

class ImportJsonUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val preferenceManager: PreferenceManager,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val zoneId = ZoneId.systemDefault()

    suspend operator fun invoke(jsonString: String): Result<ImportJsonSummary> = runCatching {
        val dtos = json.decodeFromString<List<TransactionDto>>(jsonString)
        val defaultCategoryId = resolveDefaultCategoryIdUseCase()
        val toInsert = mutableListOf<Transaction>()
        var skippedInvalidDateCount = 0
        var skippedInvalidTypeCount = 0
        var skippedDuplicateCount = 0
        
        dtos.forEach { dto ->
            val epochMillis = try {
                LocalDate.parse(dto.date, formatter).atStartOfDay(zoneId).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                skippedInvalidDateCount++
                return@forEach
            }
            val type = when (dto.type.trim().uppercase()) {
                "INCOME", "REVENU" -> TransactionType.INCOME
                "EXPENSE", "DEPENSE" -> TransactionType.EXPENSE
                else -> {
                    skippedInvalidTypeCount++
                    return@forEach
                }
            }

            // DEDUPLICATION: Check if this transaction (or something very close) already exists
            val startMs = epochMillis
            val endMs = epochMillis + (24L * 3600 * 1000) - 1
            val existing = transactionRepository.findSimilarTransaction(
                startMs = startMs,
                endMs = endMs,
                amount = dto.amount,
                type = type
            )
            if (existing != null) {
                skippedDuplicateCount++
                return@forEach
            }

            val merchant = sanitizeMerchantUseCase(dto.merchant)
            toInsert.add(
                Transaction(
                    occurredAt = epochMillis,
                    amountPositive = dto.amount,
                    type = type,
                    categoryId = defaultCategoryId,
                    merchant = merchant.displayName,
                    normalizedMerchant = merchant.normalizedKey,
                    note = dto.note,
                    source = "import"
                )
            )
        }
        
        if (toInsert.isNotEmpty()) {
            transactionRepository.insertTransactions(toInsert)
        }

        val importedCount = toInsert.size
        if (skippedInvalidDateCount > 0 || skippedInvalidTypeCount > 0 || skippedDuplicateCount > 0) {
            Log.w(
                "ImportJsonUseCase",
                "Import completed with skipped rows (invalidDate=$skippedInvalidDateCount, invalidType=$skippedInvalidTypeCount, duplicates=$skippedDuplicateCount)"
            )
        }
        preferenceManager.setLastJsonImportSummary(
            imported = importedCount,
            skippedDate = skippedInvalidDateCount,
            skippedType = skippedInvalidTypeCount
        )
        ImportJsonSummary(
            importedCount = importedCount,
            skippedInvalidDateCount = skippedInvalidDateCount,
            skippedInvalidTypeCount = skippedInvalidTypeCount,
            skippedDuplicateCount = skippedDuplicateCount
        )
    }
}
