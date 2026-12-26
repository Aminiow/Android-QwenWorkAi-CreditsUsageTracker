package com.aminio.creditstracker

import android.os.Bundle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import java.io.File

/**
 * Settings screen. Backed by [Prefs] (default SharedPreferences), so the same keys the rest of the
 * app reads (theme_mode, language, auto_refresh_hours, refresh_on_startup) are edited here.
 */
class SettingsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        findPreference<ListPreference>("theme_mode")?.setOnPreferenceChangeListener { _, value ->
            CreditsApp.applyTheme(value as String)
            activity?.recreate()
            true
        }

        findPreference<ListPreference>("language")?.setOnPreferenceChangeListener { _, value ->
            CreditsApp.applyLanguage(value as String)
            // setApplicationLocales recreates activities; recreate this one too for an immediate swap.
            activity?.recreate()
            true
        }

        findPreference<ListPreference>("auto_refresh_hours")?.setOnPreferenceChangeListener { _, value ->
            // Persisted by the framework; re-schedule background work with the new interval.
            preferenceManager.sharedPreferences?.edit()?.putString("auto_refresh_hours", value as String)?.apply()
            SyncScheduler.update(requireContext())
            true
        }

        findPreference<SwitchPreferenceCompat>("refresh_on_startup")?.setOnPreferenceChangeListener { _, value ->
            preferenceManager.sharedPreferences?.edit()?.putBoolean("refresh_on_startup", value as Boolean)?.apply()
            true
        }

        findPreference<Preference>("clear_cache")?.setOnPreferenceClickListener {
            clearCache()
            android.widget.Toast.makeText(requireContext(), R.string.cache_cleared, android.widget.Toast.LENGTH_SHORT).show()
            true
        }
    }

    private fun clearCache() {
        val ctx = requireContext().applicationContext
        fun deleteChildren(dir: File) {
            dir.listFiles()?.forEach { f ->
                if (f.isDirectory) { deleteChildren(f); f.delete() } else f.delete()
            }
        }
        ctx.cacheDir?.let { deleteChildren(it) }
        ctx.externalCacheDir?.let { deleteChildren(it) }
    }
}
