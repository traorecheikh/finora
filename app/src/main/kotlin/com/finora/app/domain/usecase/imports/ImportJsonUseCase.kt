package com.finora.app.domain.usecase.imports

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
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
    val amount: Double,
    val type: String,
    val merchant: String? = null,
    val note: String? = null
)

class ImportJsonUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val zoneId = ZoneId.systemDefault()

    suspend operator fun invoke(jsonString: String): Result<Int> = runCatching {
        val dtos = json.decodeFromString<List<TransactionDto>>(jsonString)
        var count = 0
        dtos.forEach { dto ->
            val epochMillis = try {
                LocalDate.parse(dto.date, formatter).atStartOfDay(zoneId).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                System.currentTimeMillis()
            }
            val type = when (dto.type.uppercase()) {
                "INCOME", "REVENU" -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }
            transactionRepository.insertTransaction(
                Transaction(
                    occurredAt = epochMillis,
                    amountPositive = dto.amount,
                    type = type,
                    categoryId = 1L,
                    merchant = dto.merchant,
                    note = dto.note,
                    source = "import"
                )
            )
            count++
        }
        count
    }
}
