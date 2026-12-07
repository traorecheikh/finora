package com.finora.app.core.security

import android.app.KeyguardManager
import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the device has a secure lock (PIN, pattern, password; biometrics require one). */
interface DeviceSecurity {
    fun isDeviceSecure(): Boolean
}

@Singleton
class AndroidDeviceSecurity @Inject constructor(
    @ApplicationContext private val context: Context
) : DeviceSecurity {
    override fun isDeviceSecure(): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DeviceSecurityModule {
    @Binds
    abstract fun bindDeviceSecurity(impl: AndroidDeviceSecurity): DeviceSecurity
}
