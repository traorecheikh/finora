package com.finora.app.domain.usecase.imports

import com.finora.app.core.platform.Log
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
import com.finora.app.core.compat.Normalizer
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.time.DateTimeParseException
import com.finora.app.core.time.ResolverStyle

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
    val skippedDuplicateCount: Int = 0,
    val skippedInvalidAmountCount: Int = 0
)

class ImportTooLargeException(val sizeChars: Int, val maxChars: Int) :
    IllegalArgumentException("Fichier trop volumineux ($sizeChars caractères, maximum $maxChars)")

/**
 * Imports a JSON array of transactions.
 *
 * The file is validated completely before anything is written; all accepted rows are then inserted
 * in a single batch (one Room transaction), so an import is all-or-nothing. Recording the "last
 * import" summary in preferences happens afterwards and is best-effort: if it fails, the import is
 * still reported as successful, matching what is in the database.
 */
class ImportJsonUseCase(
    private val transactionRepository: TransactionRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val recordSummary: suspend (ImportJsonSummary) -> Unit,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase
) {
    constructor(
        transactionRepository: TransactionRepository,
        resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
        preferenceManager: PreferenceManager,
        sanitizeMerchantUseCase: SanitizeMerchantUseCase
    ) : this(
        transactionRepository,
        resolveDefaultCategoryIdUseCase,
        { s: ImportJsonSummary ->
            preferenceManager.setLastJsonImportSummary(
                imported = s.importedCount,
                skippedDate = s.skippedInvalidDateCount,
                skippedType = s.skippedInvalidTypeCount
            )
        },
        sanitizeMerchantUseCase
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val formatter = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)
    private val zoneId = ZoneId.systemDefault()

    private data class DedupKey(
        val day: LocalDate,
        val type: TransactionType,
        val amount: Long,
        val merchant: String,
        val note: String
    )

    suspend operator fun invoke(jsonString: String): Result<ImportJsonSummary> = runCatching {
        if (jsonString.length > MAX_IMPORT_CHARS) throw ImportTooLargeException(jsonString.length, MAX_IMPORT_CHARS)
        val dtos = json.decodeFromString<List<TransactionDto>>(jsonString)
        val defaultCategoryId = resolveDefaultCategoryIdUseCase()
        var skippedInvalidDateCount = 0
        var skippedInvalidTypeCount = 0
        var skippedInvalidAmountCount = 0

        // 1. Validate every row (no writes yet).
        val candidates = mutableListOf<Pair<DedupKey, Transaction>>()
        dtos.forEach { dto ->
            val day = parseDate(dto.date)
            if (day == null) {
                skippedInvalidDateCount++
                return@forEach
            }
            val type = parseType(dto.type)
            if (type == null) {
                skippedInvalidTypeCount++
                return@forEach
            }
            if (dto.amount <= 0L || dto.amount > MAX_AMOUNT) {
                skippedInvalidAmountCount++
                return@forEach
            }
            val merchant = sanitizeMerchantUseCase(dto.merchant?.trim()?.take(MAX_MERCHANT_LENGTH))
            val note = dto.note?.trim()?.take(MAX_NOTE_LENGTH)?.takeIf { it.isNotEmpty() }
            val tx = Transaction(
                occurredAt = day.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                amountPositive = dto.amount,
                type = type,
                categoryId = defaultCategoryId,
                merchant = merchant.displayName,
                normalizedMerchant = merchant.normalizedKey,
                note = note,
                source = "import"
            )
            candidates += dedupKey(day, type, dto.amount, merchant.normalizedKey, note) to tx
        }

        // 2. Deduplicate against existing rows by (day, type, amount, merchant, note), as a multiset:
        //    two identical coffees in the file are both kept, unless the database already has them.
        val existingCounts = HashMap<DedupKey, Int>()
        candidates.minOfOrNull { it.first.day }?.let { minDay ->
            transactionRepository.getTransactionsSince(minDay.atStartOfDay(zoneId).toInstant().toEpochMilli())
                .forEach { t ->
                    val day = Instant.ofEpochMilli(t.occurredAt).atZone(zoneId).toLocalDate()
                    val key = dedupKey(day, t.type, t.amountPositive, t.normalizedMerchant, t.note)
                    existingCounts[key] = (existingCounts[key] ?: 0) + 1
                }
        }
        val toInsert = ArrayList<Transaction>(candidates.size)
        var skippedDuplicateCount = 0
        candidates.forEach { (key, tx) ->
            val remaining = existingCounts[key] ?: 0
            if (remaining > 0) {
                existingCounts[key] = remaining - 1
                skippedDuplicateCount++
            } else {
                toInsert += tx
            }
        }

        // 3. One batch insert = one database transaction.
        if (toInsert.isNotEmpty()) {
            transactionRepository.insertTransactions(toInsert)
        }

        val summary = ImportJsonSummary(
            importedCount = toInsert.size,
            skippedInvalidDateCount = skippedInvalidDateCount,
            skippedInvalidTypeCount = skippedInvalidTypeCount,
            skippedDuplicateCount = skippedDuplicateCount,
            skippedInvalidAmountCount = skippedInvalidAmountCount
        )
        if (skippedInvalidDateCount + skippedInvalidTypeCount + skippedDuplicateCount + skippedInvalidAmountCount > 0) {
            Log.w(
                TAG,
                "Import completed with skipped rows (invalidDate=$skippedInvalidDateCount, invalidType=$skippedInvalidTypeCount, " +
                    "invalidAmount=$skippedInvalidAmountCount, duplicates=$skippedDuplicateCount)"
            )
        }
        // Best-effort: the data is committed, a preferences failure must not report the import as failed.
        runCatching { recordSummary(summary) }
            .onFailure { Log.w(TAG, "Could not record import summary: ${it::class.simpleName}") }
        summary
    }

    private fun dedupKey(day: LocalDate, type: TransactionType, amount: Long, merchant: String?, note: String?) =
        DedupKey(day, type, amount, merchant?.trim()?.lowercase().orEmpty(), note?.trim().orEmpty())

    private fun parseDate(raw: String): LocalDate? {
        val date = try {
            LocalDate.parse(raw.trim(), formatter)
        } catch (_: DateTimeParseException) {
            return null
        }
        return date.takeIf { it.year in MIN_YEAR..MAX_YEAR }
    }

    private fun parseType(raw: String): TransactionType? {
        val folded = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .uppercase()
        return when (folded) {
            "INCOME", "REVENU", "REVENUS", "ENTREE", "CREDIT" -> TransactionType.INCOME
            "EXPENSE", "DEPENSE", "DEPENSES", "SORTIE", "DEBIT" -> TransactionType.EXPENSE
            else -> null
        }
    }

    companion object {
        private const val TAG = "ImportJsonUseCase"
        /** About 16 MB of JSON (~190k rows): bigger files are refused before parsing. */
        const val MAX_IMPORT_CHARS = 16 * 1024 * 1024
        const val MAX_MERCHANT_LENGTH = 120
        const val MAX_NOTE_LENGTH = 500
        /** 1 000 milliards FCFA: anything above is a typo or garbage. */
        const val MAX_AMOUNT = 1_000_000_000_000L
        private const val MIN_YEAR = 1970
        private const val MAX_YEAR = 2100
        private val DIACRITICS = Regex("\\p{M}+")
    }
}
