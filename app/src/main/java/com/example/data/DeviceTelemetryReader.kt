package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.util.UUID

data class DeviceTelemetrySnapshot(
    val deviceId: String,
    val deviceName: String,
    val androidVersion: String,
    val batteryPercent: Int,
    val freeStorageMb: Long,
    val freeRamMb: Long,
    val networkType: String
)

object DeviceTelemetryReader {
    private const val PREFS_NAME = "clouddroid_device_prefs"
    private const val KEY_DEVICE_ID = "cloud_device_id"

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank() && existing.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return existing
        }
        val modelPrefix = Build.MODEL
            .replace(Regex("[^a-zA-Z0-9]"), "_")
            .take(18)
            .ifBlank { "android" }
        val shortUuid = UUID.randomUUID().toString().replace("-", "").take(12)
        val newId = "dev_${modelPrefix}_$shortUuid"
        prefs.edit().putString(KEY_DEVICE_ID, newId).apply()
        return newId
    }

    fun readSnapshot(context: Context): DeviceTelemetrySnapshot {
        val appContext = context.applicationContext
        val manufacturer = Build.MANUFACTURER.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase() else it.toString()
        }
        val deviceName = if (Build.MODEL.startsWith(manufacturer, ignoreCase = true)) {
            Build.MODEL
        } else {
            "$manufacturer ${Build.MODEL}"
        }.trim().take(100).ifBlank { "Android Device" }

        val androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})".take(40)

        val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawBattery = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val batteryPercent = if (rawBattery in 0..100) rawBattery else 100

        val freeStorageMb = try {
            val stat = StatFs(Environment.getDataDirectory().path)
            (stat.availableBytes / (1024L * 1024L)).coerceAtLeast(0L)
        } catch (_: Exception) {
            0L
        }

        val freeRamMb = try {
            val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            activityManager?.getMemoryInfo(memInfo)
            (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        } catch (_: Exception) {
            0L
        }

        val networkType = readNetworkType(appContext)

        return DeviceTelemetrySnapshot(
            deviceId = getOrCreateDeviceId(appContext),
            deviceName = deviceName,
            androidVersion = androidVersion,
            batteryPercent = batteryPercent,
            freeStorageMb = freeStorageMb,
            freeRamMb = freeRamMb,
            networkType = networkType
        )
    }

    private fun readNetworkType(context: Context): String {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "غير معروف"
            val network = cm.activeNetwork ?: return "غير متصل"
            val caps = cm.getNetworkCapabilities(network) ?: return "غير متصل"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "بيانات الهاتف"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "شبكة نشطة"
            }
        } catch (_: Exception) {
            "متصل"
        }
    }
}
