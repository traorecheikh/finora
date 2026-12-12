package com.finora.app.core.security

/** Whether the device has a secure lock (PIN, pattern, password; biometrics require one). */
interface DeviceSecurity {
    fun isDeviceSecure(): Boolean
}
