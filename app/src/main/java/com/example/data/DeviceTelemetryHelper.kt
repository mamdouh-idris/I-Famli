package com.example.data

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import com.example.services.GuardianAccessibilityService

data class DeviceTelemetry(
    val deviceModel: String,
    val batteryLevel: Long,
    val charging: Boolean,
    val networkType: NetworkType,
    val accessibilityEnabled: Boolean,
)

data class CoarseLocationSnapshot(
    val label: String,
    val latitude: Double,
    val longitude: Double,
)

object DeviceTelemetryHelper {

    fun collect(context: Context): DeviceTelemetry {
        val appContext = context.applicationContext
        val (batteryLevel, charging) = readBattery(appContext)
        val networkType = readNetworkType(appContext)
        val model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
            .trim()
            .take(60)
        return DeviceTelemetry(
            deviceModel = model,
            batteryLevel = batteryLevel,
            charging = charging,
            networkType = networkType,
            accessibilityEnabled = isAccessibilityServiceEnabled(appContext),
        )
    }

    private fun readBattery(context: Context): Pair<Long, Boolean> {
        val batteryIntent: Intent? = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).toLong().coerceIn(0L, 100L)
        } else {
            val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.toLong()?.coerceIn(0L, 100L) ?: 100L
        }
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return pct to isCharging
    }

    private fun readNetworkType(context: Context): NetworkType {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkType.UNKNOWN
        val network = cm.activeNetwork ?: return NetworkType.OFFLINE
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkType.WIFI
            else -> NetworkType.OFFLINE
        }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (GuardianAccessibilityService.isRunning) return true
        val expected = ComponentName(context, GuardianAccessibilityService::class.java)
            .flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    @SuppressLint("MissingPermission")
    fun readLastKnownCoarseLocation(context: Context): CoarseLocationSnapshot? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        val best: Location = providers.mapNotNull { provider ->
            try {
                if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null
            } catch (_: SecurityException) {
                null
            }
        }.maxByOrNull { it.time } ?: return null

        val latStr = "%.4f".format(best.latitude)
        val lngStr = "%.4f".format(best.longitude)
        return CoarseLocationSnapshot(
            label = "إحداثيات تقريبية ($latStr, $lngStr)",
            latitude = best.latitude,
            longitude = best.longitude,
        )
    }
}
