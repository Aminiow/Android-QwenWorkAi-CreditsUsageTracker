package com.aminio.creditstracker

import android.content.Context
import androidx.preference.PreferenceManager

/** Thin wrapper over SharedPreferences for app settings + last-sync bookkeeping. */
class Prefs(context: Context) {

    private val sp = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    // theme: "light" | "dark" | "system"
    var themeMode: String
        get() = sp.getString(KEY_THEME, "light") ?: "light"
        set(v) = sp.edit().putString(KEY_THEME, v).apply()

    // language: "en" | "fa" | "system"
    var language: String
        get() = sp.getString(KEY_LANG, "en") ?: "en"
        set(v) = sp.edit().putString(KEY_LANG, v).apply()

    // auto refresh interval in hours; 0 = disabled
    var autoRefreshHours: Int
        get() = sp.getString(KEY_INTERVAL, "0")?.toIntOrNull() ?: 0
        set(v) = sp.edit().putString(KEY_INTERVAL, v.toString()).apply()

    var refreshOnStartup: Boolean
        get() = sp.getBoolean(KEY_REFRESH_START, true)
        set(v) = sp.edit().putBoolean(KEY_REFRESH_START, v).apply()

    var lastSync: Long
        get() = sp.getLong(KEY_LAST_SYNC, 0L)
        set(v) = sp.edit().putLong(KEY_LAST_SYNC, v).apply()

    var isLoggedIn: Boolean
        get() = sp.getBoolean(KEY_LOGGED_IN, false)
        set(v) = sp.edit().putBoolean(KEY_LOGGED_IN, v).apply()

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_LANG = "language"
        private const val KEY_INTERVAL = "auto_refresh_hours"
        private const val KEY_REFRESH_START = "refresh_on_startup"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_LOGGED_IN = "logged_in"
    }
}
