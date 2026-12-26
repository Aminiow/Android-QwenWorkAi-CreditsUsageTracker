package com.aminio.creditstracker

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.aminio.creditstracker.databinding.ItemHistoryBinding
import java.util.Locale

class HistoryAdapter(private var items: List<Transaction>) :
    RecyclerView.Adapter<HistoryAdapter.VH>() {

    class VH(val b: ItemHistoryBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(list: List<Transaction>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val t = items[position]
        h.b.time.text = t.time.ifBlank { "—" }
        h.b.source.text = t.source.ifBlank { "—" }
        h.b.details.text = t.details.ifBlank { "—" }
        val neg = t.change < 0
        h.b.change.text = if (neg) t.change.toString() else "+" + String.format(Locale.US, "%.2f", t.change)
        h.b.change.setTextColor(
            ContextCompat.getColor(
                h.itemView.context,
                if (neg) R.color.credit_neg else R.color.credit_pos
            )
        )
        // The website does not expose a running balance, so keep this hidden unless present.
        if (t.balanceAfter == null) {
            h.b.balanceAfter.visibility = ViewGroup.GONE
            h.b.balanceAfter.text = ""
        } else {
            h.b.balanceAfter.visibility = ViewGroup.VISIBLE
            h.b.balanceAfter.text =
                h.itemView.context.getString(R.string.balance_after, String.format(Locale.US, "%.2f", t.balanceAfter))
        }
    }
}
