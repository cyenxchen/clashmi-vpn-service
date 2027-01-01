package com.cyenx.clashmi.clashmi_vpn_service

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.location.LocationManagerCompat
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

internal fun forkLocationRequest(sdk: Int, foreground: Boolean, background: Boolean): String = when {
    !foreground -> "foreground"
    sdk < 29 || background -> "none"
    sdk == 29 -> "background"
    else -> "settings"
}

internal data class NetworkLocationAccess(
    val foreground: Boolean,
    val background: Boolean,
    val locationEnabled: Boolean,
) {
    val canPause get() = foreground && background && locationEnabled
}

internal fun Context.networkLocationAccess(): NetworkLocationAccess {
    fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    val foreground = granted(Manifest.permission.ACCESS_FINE_LOCATION)
    val background = foreground && (Build.VERSION.SDK_INT < 29 || granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    val enabled = runCatching {
        LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))
    }.getOrDefault(false)
    return NetworkLocationAccess(foreground, background, enabled)
}

internal class ForkLocationPermissions(private val context: Context, private val activity: () -> Activity?) {
    private var pending: MethodChannel.Result? = null
    private val requestCode = 7312
    private val settingsCode = 7313

    private fun status() = context.networkLocationAccess().let {
        mapOf("foreground" to it.foreground, "background" to it.background, "locationEnabled" to it.locationEnabled)
    }

    fun handle(call: MethodCall, result: MethodChannel.Result): Boolean {
        when (call.method) {
            "networkLocationStatus" -> result.success(status())
            "requestNetworkLocationForeground" -> {
                if (status()["foreground"] == true) result.success(status())
                else request(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), result)
            }
            "requestNetworkLocationBackground" -> {
                val state = status()
                when (forkLocationRequest(Build.VERSION.SDK_INT, state["foreground"] == true, state["background"] == true)) {
                    "foreground" -> result.error("foreground_required", "Grant foreground location first", null)
                    "background" -> request(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), result)
                    "settings" -> openSettings(result)
                    else -> result.success(status())
                }
            }
            "openNetworkLocationSettings" -> openSettings(result)
            "openSystemLocationSettings" -> openSettings(result, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            else -> return false
        }
        return true
    }

    private fun openSettings(
        result: MethodChannel.Result,
        intent: Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
    ) = launch(result) { it.startActivityForResult(intent, settingsCode) }

    private fun request(permissions: Array<String>, result: MethodChannel.Result) =
        launch(result) { it.requestPermissions(permissions, requestCode) }

    private fun launch(result: MethodChannel.Result, action: (Activity) -> Unit) {
        val current = activity()
        if (current == null) { result.error("activity_required", "Location permission requires an Activity", null); return }
        if (pending != null) { result.error("request_pending", "Location permission request already pending", null); return }
        pending = result
        try {
            action(current)
        } catch (error: RuntimeException) {
            pending = null
            result.error("location_request_failed", error.message, null)
        }
    }

    fun onResult(code: Int) = code == requestCode && complete()
    fun onSettingsResult(code: Int) = code == settingsCode && complete()

    private fun complete(): Boolean {
        val result = pending ?: return false
        pending = null
        result.success(status())
        context.sendBroadcast(Intent("${context.packageName}.NETWORK_LOCATION_CHANGED").setPackage(context.packageName))
        return true
    }

    fun detach() {
        pending?.error("detached", "Plugin detached during location permission request", null)
        pending = null
    }
}
