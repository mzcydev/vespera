package com.vespera.app

import android.content.Context

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("vespera", Context.MODE_PRIVATE)

    /** True after a login. The real login is the cookie saved by ApiClient. */
    var loggedIn: Boolean
        get() = prefs.getBoolean("logged_in", false)
        set(value) {
            prefs.edit().putBoolean("logged_in", value).apply()
        }

    var baseUrl: String
        get() {
            val stored = prefs.getString("base_url", ApiClient.DEFAULT_BASE_URL) ?: ApiClient.DEFAULT_BASE_URL
            // Move saved sessions from the old API address to api-vespera.mzcy.dev.
            if (stored.trimEnd('/') == "https://vespera.mzcy.dev") return ApiClient.DEFAULT_BASE_URL
            return stored
        }
        set(value) {
            prefs.edit().putString("base_url", value).apply()
        }

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(value) {
            prefs.edit().putString("username", value).apply()
        }

    fun clear() {
        prefs.edit().remove("token").remove("logged_in").remove("username").apply()
    }
}
