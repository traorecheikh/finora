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
    val skippedInvalidTypeCount: Int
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
        var importedCount = 0
        var skippedInvalidDateCount = 0
        var skippedInvalidTypeCount = 0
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
            val merchant = sanitizeMerchantUseCase(dto.merchant)
            transactionRepository.insertTransaction(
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
            importedCount++
        }
        if (skippedInvalidDateCount > 0 || skippedInvalidTypeCount > 0) {
            Log.w(
                "ImportJsonUseCase",
                "Import completed with skipped rows (invalidDate=$skippedInvalidDateCount, invalidType=$skippedInvalidTypeCount)"
            )
        }
        preferenceManager.setLastJsonImportSummary(
            importedCount = importedCount,
            skippedInvalidDateCount = skippedInvalidDateCount,
            skippedInvalidTypeCount = skippedInvalidTypeCount
        )
        ImportJsonSummary(
            importedCount = importedCount,
            skippedInvalidDateCount = skippedInvalidDateCount,
            skippedInvalidTypeCount = skippedInvalidTypeCount
        )
    }
}
