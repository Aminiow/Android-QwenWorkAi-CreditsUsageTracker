package com.aminio.creditstracker

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.aminio.creditstracker.databinding.FragmentHistoryBinding
import com.google.android.material.datepicker.MaterialDatePicker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Transaction history: searchable and filterable list over the de-duplicated ledger.
 * Filters: kind (All / Received / Used), free-text search, and an optional date range.
 */
class HistoryFragment : Fragment() {

    private var _b: FragmentHistoryBinding? = null
    private val b get() = _b!!
    private lateinit var store: CreditsStore
    private lateinit var adapter: HistoryAdapter

    private var kind: String? = null
    private var query: String? = null
    private var fromEpoch = 0L
    private var toEpoch = 0L

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentHistoryBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        store = Db.get(requireContext())
        adapter = HistoryAdapter(emptyList())
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = adapter

        b.chipGroup.setOnCheckedStateChangeListener { _, checked ->
            kind = when (checked.firstOrNull()) {
                R.id.chipReceived -> "received"
                R.id.chipConsumed -> "used"
                else -> null
            }
            reload()
        }
        b.search.doAfterTextChanged { query = it?.toString()?.trim()?.ifBlank { null }; reload() }
        b.fromBtn.setOnClickListener { pickDate(startOfDay = true) { e -> fromEpoch = e; updateDateButtons(); reload() } }
        b.toBtn.setOnClickListener { pickDate(startOfDay = false) { e -> toEpoch = e; updateDateButtons(); reload() } }
        b.clearBtn.setOnClickListener {
            kind = null; query = null; fromEpoch = 0; toEpoch = 0
            b.chipGroup.check(R.id.chipAll)
            b.search.setText("")
            updateDateButtons()
            reload()
        }
        AppState.lastSnapshot.observe(viewLifecycleOwner) { reload() }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        if (_b == null) return
        val items = store.transactions(kind, query, fromEpoch, toEpoch)
        adapter.submit(items)
        b.empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.countLabel.text = getString(R.string.tx_count, items.size)
    }

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    private fun updateDateButtons() {
        b.fromBtn.text = if (fromEpoch > 0) dateFmt.format(fromEpoch) else getString(R.string.date_from)
        b.toBtn.text = if (toEpoch > 0) dateFmt.format(toEpoch) else getString(R.string.date_to)
    }

    private fun pickDate(startOfDay: Boolean, onPicked: (Long) -> Unit) {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(getString(R.string.pick_date))
            .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
            .build()
        picker.addOnPositiveButtonClickListener { utc ->
            // The picker returns UTC midnight of the chosen day. Rebuild it in the local zone so it
            // lines up with the transaction epochs (parsed as local wall-clock time).
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            utcCal.timeInMillis = utc
            val local = Calendar.getInstance()
            local.set(utcCal.get(Calendar.YEAR), utcCal.get(Calendar.MONTH), utcCal.get(Calendar.DAY_OF_MONTH),
                if (startOfDay) 0 else 23, if (startOfDay) 0 else 59, if (startOfDay) 0 else 59)
            local.set(Calendar.MILLISECOND, 0)
            onPicked(local.timeInMillis)
        }
        picker.show(childFragmentManager, "date")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
