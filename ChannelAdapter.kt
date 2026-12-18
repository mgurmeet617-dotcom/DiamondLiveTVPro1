package com.diamond.livetv

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class ChannelAdapter(
    private val onClick: (Channel) -> Unit,
    private val onToggleFavorite: (Channel) -> Unit,
    private val isFavorite: (String) -> Boolean,
    private val currentUrl: () -> String?
) : RecyclerView.Adapter<ChannelAdapter.VH>() {

    private var items: List<Channel> = emptyList()

    fun setItems(list: List<Channel>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(val view: View) : RecyclerView.ViewHolder(view) {
        val logo: ImageView = view.findViewById(R.id.logo)
        val name: TextView = view.findViewById(R.id.name)
        val group: TextView = view.findViewById(R.id.group)
        val fav: TextView = view.findViewById(R.id.fav)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ch = items[position]
        holder.name.text = ch.name
        holder.group.text = ch.group + "  •  " + ch.source
        holder.fav.text = if (isFavorite(ch.url)) "\u2605" else "\u2606"
        holder.view.setBackgroundColor(
            if (ch.url == currentUrl()) 0xFF2A2145.toInt() else 0xFF171426.toInt()
        )
        if (!ch.logo.isNullOrBlank()) {
            Glide.with(holder.logo)
                .load(ch.logo)
                .placeholder(R.drawable.ic_placeholder)
                .error(R.drawable.ic_placeholder)
                .centerCrop()
                .into(holder.logo)
        } else {
            Glide.with(holder.logo).clear(holder.logo)
            holder.logo.setImageResource(R.drawable.ic_placeholder)
        }
        holder.view.setOnClickListener { onClick(ch) }
        holder.fav.setOnClickListener { onToggleFavorite(ch) }
    }
}
