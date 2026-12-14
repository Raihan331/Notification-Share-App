package com.notifshare.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class NotifAdapter(
    private val list: MutableList<NotifModel>,
    private val onBlockClick: (String, String) -> Unit
) : RecyclerView.Adapter<NotifAdapter.NotifViewHolder>() {

    class NotifViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvAppName: TextView = view.findViewById(R.id.tvAppName)
        val btnBlockApp: Button = view.findViewById(R.id.btnBlockApp)
        val tvNotifTitle: TextView = view.findViewById(R.id.tvNotifTitle)
        val tvNotifText: TextView = view.findViewById(R.id.tvNotifText)
        val tvNotifTime: TextView = view.findViewById(R.id.tvNotifTime)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotifViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_notification, parent, false)
        return NotifViewHolder(view)
    }

    override fun onBindViewHolder(holder: NotifViewHolder, position: Int) {
        val item = list[position]
        holder.tvAppName.text = item.appName
        holder.tvNotifTitle.text = item.title
        holder.tvNotifText.text = item.text
        holder.tvNotifTime.text = item.timeFormatted

        holder.btnBlockApp.setOnClickListener {
            onBlockClick(item.packageName, item.appName)
        }
    }

    override fun getItemCount(): Int = list.size

    fun updateData(newList: List<NotifModel>) {
        list.clear()
        list.addAll(newList)
        notifyDataSetChanged()
    }
}
