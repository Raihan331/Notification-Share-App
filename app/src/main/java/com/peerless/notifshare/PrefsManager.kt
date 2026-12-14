package com.notifshare.app

import android.content.Context
import android.content.SharedPreferences

class PrefsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("NotifSharePrefs", Context.MODE_PRIVATE)

    var role: String // "NONE", "SENDER", "RECEIVER"
        get() = prefs.getString("role", "NONE") ?: "NONE"
        set(value) = prefs.edit().putString("role", value).apply()

    var pairingCode: String
        get() = prefs.getString("pairing_code", "") ?: ""
        set(value) = prefs.edit().putString("pairing_code", value).apply()

    var isPaired: Boolean
        get() = prefs.getBoolean("is_paired", false)
        set(value) = prefs.edit().putBoolean("is_paired", value).apply()

    var isSendingActive: Boolean
        get() = prefs.getBoolean("is_sending_active", false)
        set(value) = prefs.edit().putBoolean("is_sending_active", value).apply()

    var isReceivingActive: Boolean
        get() = prefs.getBoolean("is_receiving_active", false)
        set(value) = prefs.edit().putBoolean("is_receiving_active", value).apply()

    fun getBlockedPackages(): MutableSet<String> {
        return prefs.getStringSet("blocked_packages", emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    fun blockPackage(packageName: String) {
        val current = getBlockedPackages()
        current.add(packageName)
        prefs.edit().putStringSet("blocked_packages", current).apply()
    }

    fun isPackageBlocked(packageName: String): Boolean {
        return getBlockedPackages().contains(packageName)
    }

    fun clearPairing() {
        prefs.edit()
            .putString("role", "NONE")
            .putString("pairing_code", "")
            .putBoolean("is_paired", false)
            .putBoolean("is_sending_active", false)
            .putBoolean("is_receiving_active", false)
            .apply()
    }
}
