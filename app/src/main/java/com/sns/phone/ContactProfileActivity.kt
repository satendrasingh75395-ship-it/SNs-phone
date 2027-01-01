package com.example.myapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ContactProfileActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contact_profile)

        val name = intent.getStringExtra("CONTACT_NAME") ?: "Unknown"
        val number = intent.getStringExtra("PHONE_NUMBER") ?: ""
        val photoUri = intent.getStringExtra("PHOTO_URI")

        findViewById<TextView>(R.id.tvProfileName).text = name
        findViewById<TextView>(R.id.tvProfileNumber).text = number
        photoUri?.let { findViewById<ImageView>(R.id.ivProfilePhoto).setImageURI(Uri.parse(it)) }

        findViewById<Button>(R.id.btnProfCall).setOnClickListener {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
        }
        findViewById<Button>(R.id.btnProfMsg).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:$number")))
        }
        findViewById<Button>(R.id.btnProfVideo).setOnClickListener {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
        }
    }
}


