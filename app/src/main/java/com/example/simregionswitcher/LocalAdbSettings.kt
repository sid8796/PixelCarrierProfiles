package com.example.simregionswitcher

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService

/** Use the same public navigation route as a long press on Android's debugging tile. */
object LocalAdbSettings {
    fun openBuildNumber(activity: Activity): Boolean {
        val args=Bundle().apply { putString(":settings:fragment_args_key","build_number") }
        return runCatching { activity.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
            .putExtra(":settings:fragment_args_key","build_number")
            .putExtra(":settings:show_fragment_args",args)) }.isSuccess
    }
    fun open(activity: Activity): Boolean {
        val settings = "com.android.settings"
        val modern = "$settings.development.qstile.AdbWirelessDebuggingDevelopmentTile"
        val legacy = "$settings.development.qstile.DevelopmentTiles\$WirelessDebugging"
        val tile = if (runCatching {
            activity.packageManager.getServiceInfo(ComponentName(settings, modern),
                PackageManager.ComponentInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong()))
        }.isSuccess) modern else legacy
        val direct = Intent(TileService.ACTION_QS_TILE_PREFERENCES).setPackage(settings)
            .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(settings, tile))
        try { activity.startActivity(direct); return true }
        catch (_: android.content.ActivityNotFoundException) {}
        catch (_: SecurityException) {}
        // OEM fallback: scroll and highlight the Wi-Fi debugging preference.
        val args = Bundle().apply { putString(":settings:fragment_args_key", "toggle_adb_wireless") }
        val fallback = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
            .putExtra(":settings:show_fragment_args", args)
        return runCatching { activity.startActivity(fallback) }.isSuccess
    }
}
