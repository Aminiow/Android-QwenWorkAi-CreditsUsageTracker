package com.aminio.creditstracker

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.aminio.creditstracker.databinding.ItemBucketBinding
import java.util.Locale

class BucketAdapter(private var items: List<Bucket>) :
    RecyclerView.Adapter<BucketAdapter.VH>() {

    class VH(val b: ItemBucketBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(list: List<Bucket>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemBucketBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val it = items[position]
        h.b.name.text = it.name.ifBlank { "Bucket" }
        h.b.remaining.text = String.format(Locale.US, "%.2f", it.remaining)
        val valid = if (it.validFrom.isNotBlank() || it.validTo.isNotBlank())
            "Valid: ${it.validFrom}  →  ${it.validTo}" else "—"
        h.b.valid.text = valid
    }
}
