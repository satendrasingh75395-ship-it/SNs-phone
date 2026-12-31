package com.sns.phone

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.widget.Button
import android.widget.TextView

class CallEndedActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call_ended)

        val number = intent.getStringExtra("number") ?: ""
        val duration = intent.getLongExtra("duration", 0L)

        findViewById<TextView>(R.id.tvEndedNumber).text = number
        findViewById<TextView>(R.id.tvEndedDuration).text =
            String.format("%02d:%02d", duration / 60, duration % 60)

        findViewById<Button>(R.id.btnAddToContacts).setOnClickListener {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(ContactsContract.Intents.Insert.PHONE, number)
            }
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnBlock).setOnClickListener {
            val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            startActivity(telecomManager.createManageBlockedNumbersIntent())
        }

        findViewById<Button>(R.id.btnCallAgain).setOnClickListener {
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
            finish()
        }

        findViewById<Button>(R.id.btnSendMsg).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:$number")))
            finish()
        }

        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing) finish()
        }, 5000)
    }
}
