package com.finora.app.core.security

import android.app.KeyguardManager
import android.content.Context

class AndroidDeviceSecurity(
    private val context: Context
) : DeviceSecurity {
    override fun isDeviceSecure(): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}
