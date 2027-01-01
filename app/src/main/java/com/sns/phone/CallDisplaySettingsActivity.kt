package com.example.myapp

import android.content.Context
import android.os.Bundle
import android.widget.RadioGroup
import android.widget.Switch
import androidx.appcompat.app.AppCompatActivity

class CallDisplaySettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call_display_settings)

        val prefs = getSharedPreferences("DialerPrefs", Context.MODE_PRIVATE)
        val rgMode = findViewById<RadioGroup>(R.id.rgDisplayMode)
        val swKeep = findViewById<Switch>(R.id.swKeepInPopup)

        // सेव की गई सेटिंग लोड करें
        when (prefs.getString("DISPLAY_MODE", "FULL")) {
            "FULL" -> rgMode.check(R.id.rbFullScreen)
            "SMALL" -> rgMode.check(R.id.rbSmallPopup)
            "MINI" -> rgMode.check(R.id.rbMiniPopup)
        }
        swKeep.isChecked = prefs.getBoolean("KEEP_POPUP", false)

        rgMode.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.rbSmallPopup -> "SMALL"
                R.id.rbMiniPopup -> "MINI"
                else -> "FULL"
            }
            prefs.edit().putString("DISPLAY_MODE", mode).apply()
        }

        swKeep.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("KEEP_POPUP", isChecked).apply()
        }
    }
}




