package com.finora.app.core.compat

internal actual fun platformNormalize(text: String, form: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.valueOf(form))

actual typealias AtomicBoolean = java.util.concurrent.atomic.AtomicBoolean
