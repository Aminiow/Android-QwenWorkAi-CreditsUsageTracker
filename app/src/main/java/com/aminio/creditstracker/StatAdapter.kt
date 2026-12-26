package com.aminio.creditstracker

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.aminio.creditstracker.databinding.ItemStatBinding
import java.util.Locale

/** A simple label + proportional bar + value row, used for "distribution by source". */
class StatAdapter(private var items: List<CreditsStore.DayStat>) :
    RecyclerView.Adapter<StatAdapter.VH>() {

    class VH(val b: ItemStatBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(list: List<CreditsStore.DayStat>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemStatBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val s = items[position]
        h.b.name.text = s.label.ifBlank { "—" }
        h.b.value.text = String.format(Locale.US, "%.2f", s.value)
        val max = items.maxOfOrNull { it.value }?.takeIf { it > 0 } ?: 1.0
        val ratio = (s.value / max).toFloat().coerceIn(0.04f, 1f)
        val total = h.b.barTrack.width
        if (total > 0) {
            val lp = h.b.barFill.layoutParams
            lp.width = (total * ratio).toInt()
            h.b.barFill.layoutParams = lp
        } else {
            h.b.barTrack.post {
                val t = h.b.barTrack.width
                val lp = h.b.barFill.layoutParams
                lp.width = (t * ratio).toInt()
                h.b.barFill.layoutParams = lp
            }
        }
    }
}
