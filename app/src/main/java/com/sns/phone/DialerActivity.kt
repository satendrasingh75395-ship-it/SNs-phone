
package com.sns.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class DialerActivity : AppCompatActivity() {

    private lateinit var etPhoneNumber: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)

        etPhoneNumber = findViewById(R.id.etPhoneNumber)

        val keys = listOf(
            R.id.key0 to "0",
            R.id.key1 to "1",
            R.id.key2 to "2",
            R.id.key3 to "3",
            R.id.key4 to "4",
            R.id.key5 to "5",
            R.id.key6 to "6",
            R.id.key7 to "7",
            R.id.key8 to "8",
            R.id.key9 to "9",
            R.id.keyStar to "*",
            R.id.keyHash to "#"
        )

        for ((id, digit) in keys) {
            findViewById<View>(id)?.setOnClickListener {
                etPhoneNumber.append(digit)
            }
        }

        // Long-press 0 to type +
        findViewById<View>(R.id.key0)?.setOnLongClickListener {
            etPhoneNumber.append("+")
            true
        }

        // Backspace
        val btnBackspace = findViewById<ImageButton>(R.id.btnBackspace)
        btnBackspace?.setOnClickListener {
            val current = etPhoneNumber.text.toString()
            if (current.isNotEmpty()) {
                etPhoneNumber.setText(current.dropLast(1))
                etPhoneNumber.setSelection(etPhoneNumber.text.length)
            }
        }
        btnBackspace?.setOnLongClickListener {
            etPhoneNumber.setText("")
            true
        }

        // Call button
        findViewById<ImageButton>(R.id.btnCall)?.setOnClickListener {
            val number = etPhoneNumber.text.toString().trim()
            if (number.isEmpty()) {
                Toast.makeText(this, "Enter a number", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
                == PackageManager.PERMISSION_GRANTED
            ) {
                startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
            } else {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), 101)
            }
        }

        // Video call button
        findViewById<ImageButton>(R.id.btnVideoCall)?.setOnClickListener {
            Toast.makeText(this, "Video call clicked", Toast.LENGTH_SHORT).show()
        }

        // Search button
        findViewById<ImageButton>(R.id.btnSearch)?.setOnClickListener {
            Toast.makeText(this, "Search clicked", Toast.LENGTH_SHORT).show()
        }
    }
}
