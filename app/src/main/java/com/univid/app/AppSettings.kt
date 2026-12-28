package com.univid.app.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// The choices made on the Settings page, saved on the phone
object AppSettings {
    private var prefs: SharedPreferences? = null

    // 0 means the best quality available
    var quality by mutableStateOf(1080)
        private set
    var wifiOnly by mutableStateOf(false)
        private set
    var trueBlack by mutableStateOf(false)
        private set

    fun init(context: Context) {
        val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = saved
        quality = saved.getInt("quality", 1080)
        wifiOnly = saved.getBoolean("wifiOnly", false)
        trueBlack = saved.getBoolean("trueBlack", false)
    }

    fun chooseQuality(value: Int) {
        quality = value
        prefs?.edit()?.putInt("quality", value)?.apply()
    }

    fun chooseWifiOnly(value: Boolean) {
        wifiOnly = value
        prefs?.edit()?.putBoolean("wifiOnly", value)?.apply()
    }

    fun chooseTrueBlack(value: Boolean) {
        trueBlack = value
        prefs?.edit()?.putBoolean("trueBlack", value)?.apply()
    }

    // True when "Wi-Fi Only" is on and the phone is not on Wi-Fi or a cable
    fun blocksDownload(context: Context): Boolean {
        if (!wifiOnly) return false
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return true
        return !network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !network.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}