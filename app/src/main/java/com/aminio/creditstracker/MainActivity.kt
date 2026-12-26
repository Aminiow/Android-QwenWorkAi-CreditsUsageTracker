package com.aminio.creditstracker

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.aminio.creditstracker.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Host activity: toolbar + bottom navigation across Dashboard / Statistics / History / Account.
 *
 * It owns the transient WebView (inside [R.id.webHost]) used to scrape the usage page and the
 * single sync loop. Fragments read results from [AppState] + the database, so this class only has
 * to drive sync and navigation.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private var syncing = false

    private val loginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // After returning from login we try to read the credits.
            startSync()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        InsetHelper.apply(this, b.toolbar, b.bottomNav)
        setSupportActionBar(b.toolbar)

        prefs = Prefs(this)
        SyncScheduler.update(this)

        b.bottomNav.setOnItemSelectedListener { item ->
            showFragment(item.itemId)
            true
        }
        if (savedInstanceState == null) {
            b.bottomNav.selectedItemId = R.id.nav_dashboard
        }

        AppState.syncStatus.observe(this) { status ->
            b.progress.visibility = if (status == SyncStatus.Running) View.VISIBLE else View.GONE
            if (status == SyncStatus.NeedLogin && !prefs.isLoggedIn) promptLogin()
        }
        AppState.lastResultMessage.observe(this) { msg ->
            if (!msg.isNullOrBlank()) toast(msg)
        }

        if (prefs.refreshOnStartup) startSync()
    }

    private fun showFragment(id: Int) {
        val (tag, factory) = when (id) {
            R.id.nav_stats -> "stats" to { StatisticsFragment() as Fragment }
            R.id.nav_history -> "history" to { HistoryFragment() as Fragment }
            R.id.nav_account -> "account" to { AccountFragment() as Fragment }
            else -> "dashboard" to { DashboardFragment() as Fragment }
        }
        val fm = supportFragmentManager
        val existing = fm.findFragmentByTag(tag)
        fm.beginTransaction().apply {
            fm.fragments.forEach { if (it !== existing) hide(it) }
            if (existing == null) add(R.id.navHost, factory(), tag) else show(existing)
        }.commit()
    }

    fun startSync() {
        if (syncing) return
        syncing = true
        AppState.setSync(SyncStatus.Running)
        SyncEngine(this).sync(getString(R.string.usage_url), b.webHost) { result ->
            runOnUiThread {
                syncing = false
                when (result) {
                    is SyncResult.Success -> {
                        AppState.setSync(SyncStatus.Success)
                        val added = result.newTransactions
                        AppState.lastResultMessage.postValue(
                            if (added > 0) getString(R.string.sync_new, added)
                            else getString(R.string.sync_up_to_date)
                        )
                    }
                    SyncResult.NotLoggedIn -> {
                        // A genuine login screen was detected. Keep any cached data on screen.
                        prefs.isLoggedIn = false
                        AppState.setSync(SyncStatus.NeedLogin)
                    }
                    is SyncResult.Failed -> {
                        // Transient (slow render / network). Keep last data; only treat as logged-out
                        // if the user was never signed in and we have nothing to show.
                        if (!prefs.isLoggedIn && AppState.lastSnapshot.value == null) {
                            AppState.setSync(SyncStatus.NeedLogin)
                        } else {
                            AppState.setSync(SyncStatus.Failed)
                            AppState.lastResultMessage.postValue(getString(R.string.sync_failed_keep_data))
                        }
                    }
                }
            }
        }
    }

    private fun promptLogin() {
        if (isFinishing) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.need_login_title)
            .setMessage(R.string.need_login_msg)
            .setPositiveButton(R.string.go_login) { _, _ -> openLogin() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun openLogin() {
        loginLauncher.launch(Intent(this, LoginActivity::class.java))
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean = when (item.itemId) {
        R.id.action_refresh -> { startSync(); true }
        R.id.action_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); true }
        else -> super.onOptionsItemSelected(item)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (b.bottomNav.selectedItemId != R.id.nav_dashboard) {
            b.bottomNav.selectedItemId = R.id.nav_dashboard
        } else {
            super.onBackPressed()
        }
    }

    private fun toast(msg: String) =
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
}
