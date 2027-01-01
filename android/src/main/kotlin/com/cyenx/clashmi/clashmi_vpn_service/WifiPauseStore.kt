package com.cyenx.clashmi.clashmi_vpn_service

import android.content.Context
import android.net.wifi.WifiManager

internal class WifiPauseStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("wifi_pause", Context.MODE_PRIVATE)

    fun read() = WifiPauseSettings(
        prefs.getBoolean("enabled", false),
        prefs.getStringSet("ssids", emptySet()).orEmpty(),
        prefs.getInt("delay", 3),
    )

    fun save(args: Map<*, *>) {
        val ssids = (args["ssids"] as List<*>).map { it as String }.toSet()
        val delay = args["delay"] as Int
        require(ssids.all { it.isNotBlank() && it != "<unknown ssid>" })
        require(delay in 0..60)
        prefs.edit().putStringSet("ssids", ssids).putInt("delay", delay)
            .putBoolean("enabled", args["enabled"] == true).apply()
    }

    @Suppress("DEPRECATION")
    fun status(): Map<String, Any?> {
        val settings = read()
        val current = runCatching { context.getSystemService(WifiManager::class.java).connectionInfo.ssid }.getOrNull()
        return mapOf(
            "enabled" to settings.enabled,
            "ssids" to settings.ssids.sorted(),
            "delay" to settings.delaySeconds,
            "current" to wifiName(current),
            "alwaysOn" to ClashmiVpnRuntime.pauseBlocked,
            "resumeFailed" to ClashmiVpnRuntime.resumeFailed,
            "paused" to ClashmiVpnRuntime.pausedWifi,
        )
    }
}
