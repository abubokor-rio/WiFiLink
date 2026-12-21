package com.wifilink.app

import android.content.Context
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.AttrRes
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.wifilink.app.databinding.ItemSavedBinding
import com.wifilink.app.net.SavedNetwork
import com.wifilink.app.ui.Words
import java.text.DateFormat
import java.util.Date

class SavedAdapter(private val onForget: (SavedNetwork) -> Unit) :
    RecyclerView.Adapter<SavedAdapter.Row>() {

    private var rows: List<SavedNetwork> = emptyList()

    fun show(items: List<SavedNetwork>) {
        val previous = rows
        rows = items
        val diff = object : DiffUtil.Callback() {
            override fun getOldListSize() = previous.size
            override fun getNewListSize() = items.size
            override fun areItemsTheSame(a: Int, b: Int) =
                previous[a].name == items[b].name && previous[a].protection == items[b].protection
            override fun areContentsTheSame(a: Int, b: Int) = previous[a] == items[b]
        }
        DiffUtil.calculateDiff(diff).dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Row {
        val binding = ItemSavedBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Row(binding)
    }

    override fun onBindViewHolder(holder: Row, position: Int) {
        val entry = rows[position]
        val context = holder.binding.root.context

        // Read from the live theme so an in-place day/night switch recolours rows too.
        holder.binding.savedName.setTextColor(colorOf(context, R.attr.appText))
        holder.binding.savedMeta.setTextColor(colorOf(context, R.attr.appMuted))
        val card = holder.binding.root
        card.setCardBackgroundColor(colorOf(context, R.attr.appSurface))
        card.strokeColor = colorOf(context, R.attr.appOutline)
        ImageViewCompat.setImageTintList(
            holder.binding.removeSaved,
            ColorStateList.valueOf(colorOf(context, R.attr.appBad))
        )

        holder.binding.savedName.text = entry.name
        holder.binding.savedMeta.text = context.getString(
            R.string.saved_meta,
            context.getString(Words.protection(entry.protection)),
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.addedAt))
        )
        holder.binding.removeSaved.setOnClickListener { onForget(entry) }
    }

    override fun getItemCount() = rows.size

    private fun colorOf(context: Context, @AttrRes attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return value.data
    }

    class Row(val binding: ItemSavedBinding) : RecyclerView.ViewHolder(binding.root)
}
