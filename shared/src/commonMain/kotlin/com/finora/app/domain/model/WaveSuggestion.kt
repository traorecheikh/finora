package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@kotlinx.serialization.Serializable
@Entity(
    tableName = "wave_suggestions",
    indices = [
        Index(value = ["status"]),
        Index(value = ["detectedAt"])
    ]
)
data class WaveSuggestion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Long,
    val type: TransactionType,
    val counterparty: String,
    val fee: Long? = null,
    val waveBalance: Long? = null,
    val rawText: String,
    val detectedAt: Long,
    val status: String = "pending"
)
