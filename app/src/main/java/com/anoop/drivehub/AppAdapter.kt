package com.anoop.drivehub

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val apps: MutableList<AppModel>,
    private val context: Context,
    private val onRemove: () -> Unit
) : RecyclerView.Adapter<AppAdapter.ViewHolder>() {

    private var isEditMode: Boolean = false
 
    fun toggleEditMode() {
        isEditMode = !isEditMode
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.appIcon)
        val name: TextView = view.findViewById(R.id.appName)
        val btnRemove: ImageView = view.findViewById(R.id.btnRemove)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app, parent, false)
        return ViewHolder(view)
    }

    override fun getItemCount(): Int = apps.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val app = apps[position]

        holder.icon.setImageDrawable(app.icon)
        holder.name.text = app.name

        // show / hide remove button
        holder.btnRemove.visibility = if (isEditMode) View.VISIBLE else View.GONE

        // remove action
        holder.btnRemove.setOnClickListener {
            val index = holder.adapterPosition
            if (index != RecyclerView.NO_POSITION) {
                apps.removeAt(index)
                notifyItemRemoved(index)
                onRemove()
            }
        }

        // open app (FINAL WORKING FIX)
        holder.itemView.setOnClickListener {
            try {
                val intent = holder.itemView.context.packageManager
                    .getLaunchIntentForPackage(app.packageName)

                if (intent != null) {
                    intent.addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    )
                    holder.itemView.context.startActivity(intent)
                } else {
                    android.widget.Toast.makeText(
                        holder.itemView.context,
                        "App cannot be opened",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                android.widget.Toast.makeText(
                    holder.itemView.context,
                    "Error opening app",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}