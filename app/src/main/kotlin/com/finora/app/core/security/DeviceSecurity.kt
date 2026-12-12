package com.finora.app.core.security

import android.app.KeyguardManager
import android.content.Context

/** Whether the device has a secure lock (PIN, pattern, password; biometrics require one). */
interface DeviceSecurity {
    fun isDeviceSecure(): Boolean
}

class AndroidDeviceSecurity(
    private val context: Context
) : DeviceSecurity {
    override fun isDeviceSecure(): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}
