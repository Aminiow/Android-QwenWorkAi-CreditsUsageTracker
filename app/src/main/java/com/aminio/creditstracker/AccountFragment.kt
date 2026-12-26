package com.aminio.creditstracker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import androidx.fragment.app.Fragment
import com.aminio.creditstracker.databinding.FragmentAccountBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Account: identity, plan, login status, last sync, stored record count, and logout / clear data. */
class AccountFragment : Fragment() {

    private var _b: FragmentAccountBinding? = null
    private val b get() = _b!!
    private lateinit var store: CreditsStore
    private lateinit var prefs: Prefs

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentAccountBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        store = Db.get(requireContext())
        prefs = Prefs(requireContext())

        b.loginBtn.setOnClickListener { (activity as? MainActivity)?.openLogin() }
        b.refreshBtn.setOnClickListener { (activity as? MainActivity)?.startSync() }
        b.settingsBtn.setOnClickListener {
            startActivity(android.content.Intent(requireContext(), SettingsActivity::class.java))
        }
        b.logoutBtn.setOnClickListener { confirmLogout() }
        b.clearBtn.setOnClickListener { confirmClear() }
        AppState.lastSnapshot.observe(viewLifecycleOwner) { bind() }
    }

    override fun onResume() {
        super.onResume()
        bind()
    }

    private fun bind() {
        if (_b == null) return
        val snap = AppState.lastSnapshot.value ?: store.latestSnapshot()
        b.username.text = snap?.username?.ifBlank { getString(R.string.unknown) } ?: getString(R.string.unknown)
        b.plan.text = getString(R.string.plan_label, snap?.plan?.ifBlank { "—" } ?: "—")
        b.loginStatus.text = getString(if (prefs.isLoggedIn) R.string.signed_in else R.string.signed_out)
        b.loginStatus.setTextColor(
            androidx.core.content.ContextCompat.getColor(
                requireContext(),
                if (prefs.isLoggedIn) R.color.credit_pos else R.color.credit_neg
            )
        )
        b.lastSync.text = if (prefs.lastSync > 0)
            getString(R.string.last_sync_label,
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(prefs.lastSync)))
        else
            getString(R.string.last_sync_label, getString(R.string.never))
        b.txCount.text = getString(R.string.tx_stored, store.transactionCount())
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.logout_confirm_title)
            .setMessage(R.string.logout_confirm_msg)
            .setPositiveButton(R.string.action_logout) { _, _ -> doLogout() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun doLogout() {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
        prefs.isLoggedIn = false
        AppState.lastSnapshot.postValue(null)
        toast(getString(R.string.logged_out))
        bind()
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.clear_data_confirm_title)
            .setMessage(R.string.clear_data_confirm_msg)
            .setPositiveButton(R.string.action_clear_data) { _, _ ->
                store.clearAllData()
                AppState.lastSnapshot.postValue(null)
                toast(getString(R.string.data_cleared))
                bind()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun toast(msg: String) =
        android.widget.Toast.makeText(requireContext(), msg, android.widget.Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
