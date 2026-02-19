package com.finora.app.domain.usecase.imports

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.serialization.json.Json
import javax.inject.Inject

class ImportJsonUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository
) {
    suspend operator fun invoke(jsonString: String) {
        // Implementation for JSON import mapping
    }
}
