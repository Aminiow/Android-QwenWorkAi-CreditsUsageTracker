package com.aminio.creditstracker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.aminio.creditstracker.databinding.FragmentStatisticsBinding

/**
 * Statistics: balance-over-time trend, daily and monthly consumed bars, and a breakdown by source.
 * Charts only render when there is real captured data; otherwise they show a "no data" hint.
 */
class StatisticsFragment : Fragment() {

    private var _b: FragmentStatisticsBinding? = null
    private val b get() = _b!!
    private lateinit var store: CreditsStore
    private lateinit var consumedSrcAdapter: StatAdapter
    private lateinit var receivedSrcAdapter: StatAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentStatisticsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        store = Db.get(requireContext())
        consumedSrcAdapter = StatAdapter(emptyList())
        receivedSrcAdapter = StatAdapter(emptyList())
        b.consumedBySource.layoutManager = LinearLayoutManager(requireContext())
        b.consumedBySource.adapter = consumedSrcAdapter
        b.receivedBySource.layoutManager = LinearLayoutManager(requireContext())
        b.receivedBySource.adapter = receivedSrcAdapter
        b.swipe.setOnRefreshListener { (activity as? MainActivity)?.startSync() }
        AppState.syncStatus.observe(viewLifecycleOwner) { b.swipe.isRefreshing = it == SyncStatus.Running }
        AppState.lastSnapshot.observe(viewLifecycleOwner) { bind() }
    }

    override fun onResume() {
        super.onResume()
        bind()
    }

    private fun bind() {
        if (_b == null) return
        val empty = getString(R.string.no_chart_data)

        b.trend.setValues(store.balanceSeries())

        b.dailyChart.setData(store.dailyConsumed(14).map { it.label to it.value }, empty)
        b.monthlyChart.setData(store.monthlyConsumed(12).map { it.label to it.value }, empty)

        consumedSrcAdapter.submit(store.consumedBySource())
        receivedSrcAdapter.submit(store.receivedBySource())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
