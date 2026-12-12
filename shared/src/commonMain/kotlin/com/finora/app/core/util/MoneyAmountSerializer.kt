package com.finora.app.core.util

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object MoneyAmountSerializer : KSerializer<MoneyAmount> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("MoneyAmount", PrimitiveKind.LONG)

    override fun serialize(encoder: Encoder, value: MoneyAmount) {
        encoder.encodeLong(value)
    }

    override fun deserialize(decoder: Decoder): MoneyAmount {
        if (decoder is JsonDecoder) {
            val primitive = decoder.decodeJsonElement().jsonPrimitive
            return parsePrimitive(primitive)
                ?: throw IllegalArgumentException("Invalid money amount: ${primitive.content}")
        }
        return decoder.decodeLong()
    }

    private fun parsePrimitive(primitive: JsonPrimitive): MoneyAmount? {
        if (primitive.isString) {
            return primitive.content.toMoneyAmountOrNull()
        }
        primitive.longOrNull?.let { return it }
        return primitive.content.toMoneyAmountOrNull()
    }
}
