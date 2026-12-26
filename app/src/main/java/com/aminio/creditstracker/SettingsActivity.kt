package com.aminio.creditstracker

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.aminio.creditstracker.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        InsetHelper.apply(this, b.toolbar, null)
        b.toolbar.setNavigationOnClickListener { finish() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settingsHost, SettingsFragment())
                .commit()
        }
    }
}
