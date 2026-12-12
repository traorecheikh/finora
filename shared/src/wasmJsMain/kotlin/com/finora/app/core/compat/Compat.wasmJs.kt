package com.finora.app.core.compat

private fun jsNormalize(text: String, form: String): String = js("text.normalize(form)")

internal actual fun platformNormalize(text: String, form: String): String = jsNormalize(text, form)

actual class AtomicBoolean actual constructor(initialValue: Boolean) {
    private var value = initialValue
    actual fun get(): Boolean = value
    actual fun set(newValue: Boolean) { value = newValue }
    actual fun compareAndSet(expectedValue: Boolean, newValue: Boolean): Boolean =
        if (value == expectedValue) { value = newValue; true } else false
    actual fun getAndSet(newValue: Boolean): Boolean { val old = value; value = newValue; return old }
}

actual class ConcurrentHashMap<K, V> actual constructor() : MutableMap<K, V> by HashMap()
