package com.aminio.creditstracker

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class CreditsApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        applyTheme(prefs.themeMode)
        applyLanguage(prefs.language)
    }

    companion object {
        fun applyTheme(mode: String) {
            AppCompatDelegate.setDefaultNightMode(
                when (mode) {
                    "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                    "light" -> AppCompatDelegate.MODE_NIGHT_NO
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
            )
        }

        fun applyLanguage(lang: String) {
            val locales = when (lang) {
                "fa" -> LocaleListCompat.forLanguageTags("fa")
                "en" -> LocaleListCompat.forLanguageTags("en")
                else -> LocaleListCompat.getEmptyLocaleList() // follow system
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
