package com.anoop.drivehub

import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)


        val prefsSettings = getSharedPreferences("settings", MODE_PRIVATE)

        val radioLight = findViewById<RadioButton>(R.id.radioLight)
        val radioDark = findViewById<RadioButton>(R.id.radioDark)
        val radioAuto = findViewById<RadioButton>(R.id.radioAuto)
        val group = findViewById<RadioGroup>(R.id.themeGroup)

        // 🔥 Load saved state
        val isAuto = prefsSettings.getBoolean("auto_mode", false)
        val isDark = prefsSettings.getBoolean("dark_mode", false)

        when {
            isAuto -> radioAuto.isChecked = true
            isDark -> radioDark.isChecked = true
            else -> radioLight.isChecked = true
        }

        // 🔥 Save selection
        group.setOnCheckedChangeListener { _, checkedId ->

            val editor = prefsSettings.edit()

            when (checkedId) {
                R.id.radioLight -> {
                    editor.putBoolean("auto_mode", false)
                    editor.putBoolean("dark_mode", false)
                }

                R.id.radioDark -> {
                    editor.putBoolean("auto_mode", false)
                    editor.putBoolean("dark_mode", true)
                }

                R.id.radioAuto -> {
                    editor.putBoolean("auto_mode", true)
                }
            }

            editor.apply()
        }
    }
}