package com.example.myapp

import android.content.Intent
import android.graphics.drawable.AnimationDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class IncomingCallActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_incoming_call)

        val root = findViewById<View>(R.id.rootIncoming)
        val ivPhoto = findViewById<ImageView>(R.id.ivIncomingPhoto)
        val tvName = findViewById<TextView>(R.id.tvIncomingName)
        val tvNumber = findViewById<TextView>(R.id.tvIncomingNumber)
        val tvStatus = findViewById<TextView>(R.id.tvIncomingStatus)

        val number = intent.getStringExtra("PHONE_NUMBER") ?: "+91 98765 43210"
        val isSpam = intent.getBooleanExtra("IS_SPAM", false)

        // बैकग्राउंड सेट करें
        if (isSpam) {
            root.setBackgroundResource(R.drawable.bg_spam_red)
            tvStatus.text = "Suspected Spam"
        } else {
            root.setBackgroundResource(R.drawable.bg_normal_animated)
            (root.background as? AnimationDrawable)?.apply {
                setEnterFadeDuration(1500)
                setExitFadeDuration(1500)
                start()
            }
        }

        // कॉन्टैक्ट से नाम और फ़ोटो निकालें
        val contactInfo = getContactInfoByNumber(number)
        tvName.text = if (isSpam) "Suspected Spam" else contactInfo.first
        tvNumber.text = number
        contactInfo.second?.let { photoUri ->
            ivPhoto.setImageURI(Uri.parse(photoUri))
        }

        // कॉल रिसीव -> In-Call स्क्रीन खुलेगी
        findViewById<View>(R.id.btnAnswer).setOnClickListener {
            val inCallIntent = Intent(this, InCallActivity::class.java).apply {
                putExtra("PHONE_NUMBER", number)
                putExtra("CONTACT_NAME", contactInfo.first)
                putExtra("PHOTO_URI", contactInfo.second)
            }
            startActivity(inCallIntent)
            finish()
        }

        // कॉल कट -> Call Ended स्क्रीन खुलेगी
        findViewById<View>(R.id.btnDecline).setOnClickListener {
            val endIntent = Intent(this, CallEndedActivity::class.java).apply {
                putExtra("PHONE_NUMBER", number)
                putExtra("IS_SPAM", isSpam)
                putExtra("CALL_DURATION", "00:00")
            }
            startActivity(endIntent)
            finish()
        }

        findViewById<View>(R.id.tvBlockReport).setOnClickListener {
            Toast.makeText(this, "$number को ब्लॉक/रिपोर्ट किया गया", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun getContactInfoByNumber(phoneNumber: String): Pair<String, String?> {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0) ?: phoneNumber
                val photo = cursor.getString(1)
                return Pair(name, photo)
            }
        }
        return Pair(phoneNumber, null)
    }
}


