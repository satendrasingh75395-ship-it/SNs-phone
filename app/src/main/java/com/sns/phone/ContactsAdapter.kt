package com.sns.phone

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

data class ContactEntry(
    val id: String,
    val name: String,
    val number: String,
    val photoUri: String?
)

class ContactsAdapter(
    private var fullList: List<ContactEntry>,
    private val onContactClick: (ContactEntry) -> Unit
) : RecyclerView.Adapter<ContactsAdapter.VH>() {

    private var shownList: List<ContactEntry> = fullList

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivAvatar: ImageView = view.findViewById(R.id.ivListAvatar)
        val tvName: TextView = view.findViewById(R.id.tvContactName)
        val tvNumber: TextView = view.findViewById(R.id.tvContactNumber)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_contact, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = shownList[position]
        holder.tvName.text = item.name
        holder.tvNumber.text = item.number

        if (!item.photoUri.isNullOrBlank()) {
            holder.ivAvatar.setImageURI(Uri.parse(item.photoUri))
        } else {
            holder.ivAvatar.setImageResource(android.R.drawable.ic_menu_myplaces)
        }

        holder.itemView.setOnClickListener { onContactClick(item) }
    }

    override fun getItemCount() = shownList.size

    fun filter(query: String) {
        val q = query.trim().lowercase()
        shownList = if (q.isEmpty()) {
            fullList
        } else {
            fullList.filter {
                it.name.lowercase().contains(q) || it.number.contains(q)
            }
        }
        notifyDataSetChanged()
    }
}



