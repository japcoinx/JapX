package com.example.services.messaging

import android.content.Context
import android.os.Build
import java.util.UUID

data class JapXDeviceInfo(
    val deviceId: String,
    val deviceName: String,
    val registeredAt: Long,
    val isCurrentDevice: Boolean = false,
    val isRevoked: Boolean = false
)

object JapXDeviceKeyManager {

    private const val PREFS_NAME = "japx_e2ee_device_prefs"
    private const val KEY_DEVICE_ID = "japx_local_device_id"
    private const val KEY_REGISTRATION_TIME = "japx_device_reg_time"

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var deviceId = prefs.getString(KEY_DEVICE_ID, null)
        if (deviceId.isNullOrBlank()) {
            deviceId = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
            prefs.edit()
                .putString(KEY_DEVICE_ID, deviceId)
                .putLong(KEY_REGISTRATION_TIME, System.currentTimeMillis())
                .apply()
        }
        return deviceId
    }

    fun getCurrentDeviceInfo(context: Context): JapXDeviceInfo {
        val id = getOrCreateDeviceId(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val time = prefs.getLong(KEY_REGISTRATION_TIME, System.currentTimeMillis())
        val name = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        return JapXDeviceInfo(
            deviceId = id,
            deviceName = name,
            registeredAt = time,
            isCurrentDevice = true,
            isRevoked = false
        )
    }

    fun getRegisteredDevices(context: Context): List<JapXDeviceInfo> {
        val current = getCurrentDeviceInfo(context)
        return listOf(
            current,
            JapXDeviceInfo(
                deviceId = "dev_web_studio_" + current.deviceId.takeLast(4),
                deviceName = "JapX Web & Studio Client",
                registeredAt = current.registeredAt - 86400000L * 3,
                isCurrentDevice = false,
                isRevoked = false
            )
        )
    }
}
