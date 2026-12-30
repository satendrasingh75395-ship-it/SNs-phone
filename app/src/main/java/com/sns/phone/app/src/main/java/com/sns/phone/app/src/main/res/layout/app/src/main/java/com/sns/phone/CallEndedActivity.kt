package com.sns.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.BlockedNumberContract
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class CallEndedActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call_ended)

        val number = intent.getStringExtra("number") ?: ""
        val duration = intent.getLongExtra("duration", 0L)

        findViewById<TextView>(R.id.tvEndedNumber).text = number
        findViewById<TextView>(R.id.tvEndedDuration).text =
            String.format("%02d:%02d", duration / 60, duration % 60)

        findViewById<Button>(R.id.btnAddToContacts).setOnClickListener {
            ContactSaveHelper.showSaveLocationDialog(this, number)
        }

        findViewById<Button>(R.id.btnBlock).setOnClickListener {
            startActivity(BlockedNumberContract.createManageBlockedNumbersIntent())
        }

        findViewById<Button>(R.id.btnCallAgain).setOnClickListener {
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
            finish()
        }

        findViewById<Button>(R.id.btnSendMsg).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:$number")))
            finish()
        }

        // Auto-close after 5 seconds if user doesn't tap anything
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing) finish()
        }, 5000)
    }
}







