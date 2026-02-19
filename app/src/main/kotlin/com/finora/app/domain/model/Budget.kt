package com.finora.app.domain.model

data class Budget(
    val id: Long = 0,
    val period: String, // weekly | monthly
    val scope: String, // global | category
    val categoryId: Long?,
    val limitAmount: Double,
    val rolloverPolicy: String
)
