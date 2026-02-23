package com.finora.app.features.insights

import java.io.Serializable

const val INSIGHT_ACTION_PAYLOAD_KEY = "insight_action_payload"

data class InsightActionPayload(
    val insightId: String,
    val reasonCode: String,
    val title: String,
    val actionText: String,
    val expectedImpact: Long,
    val emittedAt: Long = System.currentTimeMillis()
) : Serializable

