package com.amothecreator.wifibandscanner.wifi

import android.content.Context

/**
 * Remembers user-entered custom router admin IPs/URLs per Wi-Fi network (SSID)
 * in local on-device SharedPreferences.
 */
class RouterAdminStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(ssid: String?): String? {
        val key = keyFor(ssid)
        return prefs.getString(key, null)?.takeIf { it.isNotBlank() }
    }

    fun save(ssid: String?, rawAddress: String) {
        val key = keyFor(ssid)
        val trimmed = rawAddress.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, trimmed).apply()
        }
    }

    fun clear(ssid: String?) {
        prefs.edit().remove(keyFor(ssid)).apply()
    }

    private fun keyFor(ssid: String?): String =
        "router_admin_" + (ssid?.takeIf { it.isNotBlank() } ?: "default")

    private companion object {
        const val PREFS_NAME = "router_admin_overrides"
    }
}
