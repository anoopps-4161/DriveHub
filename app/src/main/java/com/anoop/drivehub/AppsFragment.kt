package com.anoop.drivehub

import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import android.view.*
import android.widget.GridView
import android.widget.SimpleAdapter
import androidx.fragment.app.Fragment

class AppsFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        val view = inflater.inflate(R.layout.fragment_apps, container, false)

        val isDark = ThemeManager.isDarkMode(requireContext())

        view.setBackgroundColor(
            if (isDark) Color.BLACK else Color.WHITE
        )

        val gridView = view.findViewById<GridView>(R.id.gridApps)

        val pm = requireContext().packageManager
        val appsList = mutableListOf<Map<String, Any>>()
        val launchableApps = mutableListOf<android.content.pm.ResolveInfo>()

        val intent = Intent(Intent.ACTION_MAIN, null)
        intent.addCategory(Intent.CATEGORY_LAUNCHER)

        val apps = pm.queryIntentActivities(intent, 0)

        for (app in apps) {

            val appName = app.loadLabel(pm).toString()
            val appIcon = app.loadIcon(pm)

            val map = HashMap<String, Any>()
            map["name"] = appName
            map["icon"] = appIcon

            appsList.add(map)
            launchableApps.add(app)
        }

        val adapter = SimpleAdapter(
            requireContext(),
            appsList,
            R.layout.item_app,
            arrayOf("icon", "name"),
            intArrayOf(R.id.appIcon, R.id.appName)
        )

        adapter.setViewBinder { view, data, _ ->
            if (view.id == R.id.appIcon) {
                (view as android.widget.ImageView).setImageDrawable(data as android.graphics.drawable.Drawable)
                true
            } else if (view.id == R.id.appName) {

                val isDark = ThemeManager.isDarkMode(requireContext())

                (view as android.widget.TextView).setTextColor(
                    if (isDark) Color.WHITE else Color.BLACK
                )

                view.text = data as String
                true
            } else false
        }

        gridView.adapter = adapter

        // FINAL CLICK HANDLER (CHOOSER FIX)
        gridView.setOnItemClickListener { _, _, position, _ ->
            try {
                val appInfo = launchableApps[position]
                val pkg = appInfo.activityInfo.packageName

                val pm = requireContext().packageManager
                val intent = pm.getLaunchIntentForPackage(pkg)

                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    requireActivity().startActivity(intent)
                } else {
                    android.widget.Toast.makeText(requireContext(), "App cannot be opened", android.widget.Toast.LENGTH_SHORT).show()
                }

            } catch (e: Exception) {
                android.widget.Toast.makeText(requireContext(), "Error opening app", android.widget.Toast.LENGTH_SHORT).show()
                e.printStackTrace()
            }
        }

        return view
    }

    override fun onResume() {
        super.onResume()

        val isDark = ThemeManager.isDarkMode(requireContext())

        view?.setBackgroundColor(
            if (isDark) Color.BLACK else Color.WHITE
        )

        val gridView = view?.findViewById<GridView>(R.id.gridApps)
        (gridView?.adapter as? SimpleAdapter)?.notifyDataSetChanged()
    }

}