package com.anoop.drivehub

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.*
import androidx.fragment.app.Fragment

class BluetoothFragment : Fragment() {

    private var opened = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = View(requireContext())
        view.setBackgroundColor(0xFF000000.toInt()) // no white flash
        return view
    }

    override fun onResume() {
        super.onResume()

        if (!opened) {
            opened = true

            // 🔥 TELL ACTIVITY WE OPENED BLUETOOTH
            (activity as LauncherActivity).fromBluetooth = true

            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            startActivity(intent)
        }
    }

    override fun onPause() {
        super.onPause()
        opened = false
    }
}