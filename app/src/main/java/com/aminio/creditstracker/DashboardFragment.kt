package com.aminio.creditstracker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.aminio.creditstracker.databinding.FragmentDashboardBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Dashboard: the headline numbers.
 *
 * Design note on accuracy: the only fully authoritative value is [Available], which is read live
 * from the QwenWork page. "Received" and "Spent" are sums of the *captured transaction history*,
 * which is (a) limited to the pages the site exposes and (b) does not reconcile with Available
 * because QwenWork's daily-refresh buckets expire unused at day rollover. So instead of a single
 * misleading "usage %" we show recent, reliable figures (used today / this week) plus history sums
 * and an honest reconciliation line.
 */
class DashboardFragment : Fragment() {

    private var _b: FragmentDashboardBinding? = null
    private val b get() = _b!!
    private lateinit var store: CreditsStore
    private lateinit var bucketAdapter: BucketAdapter
    private lateinit var recentAdapter: HistoryAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentDashboardBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        store = Db.get(requireContext())
        bucketAdapter = BucketAdapter(emptyList())
        recentAdapter = HistoryAdapter(emptyList())
        b.buckets.layoutManager = LinearLayoutManager(requireContext())
        b.buckets.adapter = bucketAdapter
        b.recent.layoutManager = LinearLayoutManager(requireContext())
        b.recent.adapter = recentAdapter
        b.swipe.setOnRefreshListener { (activity as? MainActivity)?.startSync() }

        AppState.syncStatus.observe(viewLifecycleOwner) {
            b.swipe.isRefreshing = it == SyncStatus.Running
        }
        AppState.lastSnapshot.observe(viewLifecycleOwner) { bind() }
    }

    override fun onResume() {
        super.onResume()
        bind()
    }

    private fun fmt(v: Double) = String.format(Locale.US, "%.2f", v)

    private fun startOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun bind() {
        if (_b == null) return
        val snap = AppState.lastSnapshot.value ?: store.latestSnapshot()
        val received = store.totalReceived()
        val consumed = store.totalConsumed()
        val usedToday = store.usedSince(startOfToday())
        val usedWeek = store.usedSince(System.currentTimeMillis() - 7L * 86_400_000L)

        if (snap == null) {
            b.empty.visibility = View.VISIBLE
            b.available.text = "—"
            b.usedToday.text = "—"
            b.usedWeek.text = "—"
            b.totalReceived.text = "—"
            b.totalConsumed.text = "—"
            b.usageLabel.text = getString(R.string.usage_unavailable)
            bucketAdapter.submit(emptyList())
            recentAdapter.submit(emptyList())
            b.lastSync.text = getString(R.string.last_sync_label, getString(R.string.never))
            return
        }

        b.empty.visibility = View.GONE
        b.available.text = fmt(snap.available)
        b.userLabel.text = getString(R.string.user_label, snap.username.ifBlank { "—" })
        b.planLabel.text = getString(R.string.plan_label, snap.plan.ifBlank { "—" })
        b.usedToday.text = fmt(usedToday)
        b.usedWeek.text = fmt(usedWeek)
        b.totalReceived.text = fmt(received)
        b.totalConsumed.text = fmt(consumed)

        // Honest reconciliation line.
        if (received > 0.0 && consumed > received + 0.5) {
            // Spending exceeds recorded receipts -> history predates the captured pages.
            b.usageLabel.text = getString(R.string.reconcile_spent_gt_received)
        } else if (received > 0.0) {
            val pct = ((consumed / received) * 100).toInt().coerceIn(0, 100)
            b.usageLabel.text = getString(R.string.usage_percent, pct)
        } else {
            b.usageLabel.text = getString(R.string.usage_unavailable)
        }
        // Gap = what the captured history cannot explain (expired daily credits / older entries).
        val gap = received - consumed - snap.available
        b.usageNote.text = if (gap > 0.5) {
            getString(R.string.reconcile_unrecorded, fmt(gap))
        } else {
            getString(R.string.reconcile_note)
        }

        b.lastSync.text = getString(
            R.string.last_sync_label,
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(snap.ts))
        )
        bucketAdapter.submit(snap.buckets)
        recentAdapter.submit(store.recentTransactions(12))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
