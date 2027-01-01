package com.example.myapp

import android.Manifest
import android.accounts.AccountManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class DialerActivity : AppCompatActivity() {

    private lateinit var tvNumber: TextView
    private lateinit var tvSuggestion: TextView
    private val currentNumber = StringBuilder()
    private val CALL_PERMISSION_CODE = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dialer)

        tvNumber = findViewById(R.id.tvDialedNumber)
        tvSuggestion = findViewById(R.id.tvSuggestion)

        val digitButtons = mapOf(
            R.id.btn0 to "0", R.id.btn1 to "1", R.id.btn2 to "2",
            R.id.btn3 to "3", R.id.btn4 to "4", R.id.btn5 to "5",
            R.id.btn6 to "6", R.id.btn7 to "7", R.id.btn8 to "8",
            R.id.btn9 to "9", R.id.btnStar to "*", R.id.btnHash to "#"
        )

        digitButtons.forEach { (id, digit) ->
            findViewById<Button>(id).setOnClickListener {
                currentNumber.append(digit)
                updateDisplay()
            }
        }

        // Long press 0 for '+'
        findViewById<Button>(R.id.btn0).setOnLongClickListener {
            currentNumber.append("+")
            updateDisplay()
            true
        }

        // Backspace button
        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            if (currentNumber.isNotEmpty()) {
                currentNumber.deleteCharAt(currentNumber.length - 1)
                updateDisplay()
            }
        }

        // Long press backspace to clear all
        findViewById<Button>(R.id.btnDelete).setOnLongClickListener {
            currentNumber.clear()
            updateDisplay()
            true
        }

        // Call button
        findViewById<Button>(R.id.btnCall).setOnClickListener {
            val number = currentNumber.toString()
            if (number.isNotEmpty()) {
                makeCall(number)
            } else {
                Toast.makeText(this, "Pehle number type karein", Toast.LENGTH_SHORT).show()
            }
        }

        // Video button
        findViewById<Button>(R.id.btnVideo).setOnClickListener {
            val number = currentNumber.toString()
            if (number.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
                startActivity(intent)
            }
        }

        // Add Contact button (SIM / Phone / Email ID choice)
        findViewById<TextView>(R.id.btnAddContactTop).setOnClickListener {
            val number = currentNumber.toString()
            if (number.isNotEmpty()) {
                showSaveLocationDialog(number)
            } else {
                Toast.makeText(this, "Pehle number type karein", Toast.LENGTH_SHORT).show()
            }
        }
        // Search button
findViewById<TextView>(R.id.btnSearch).setOnClickListener {
    startActivity(Intent(this, SearchContactsActivity::class.java))
}

    }

    private fun updateDisplay() {
        tvNumber.text = currentNumber.toString()
        tvSuggestion.text = if (currentNumber.isEmpty()) {
            "Type number to search or add..."
        } else {
            "Tap '+ Add' to save ${currentNumber}"
        }
    }

    private fun showSaveLocationDialog(phoneNumber: String) {
        val options = arrayOf("SIM Card", "Phone Storage", "Email ID (Google Account)")
        AlertDialog.Builder(this)
            .setTitle("Contact kahan save karein?")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openAddContact(phoneNumber, "sim", "SIM")
                    1 -> openAddContact(phoneNumber, "phone", "Phone")
                    2 -> chooseEmailAccountAndSave(phoneNumber)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun chooseEmailAccountAndSave(phoneNumber: String) {
        // Device mein maujood Google / Email accounts open karega
        val accountManager = AccountManager.get(this)
        val accounts = accountManager.accounts
        if (accounts.isEmpty()) {
            openAddContact(phoneNumber, null, null)
            return
        }
        val names = accounts.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Email ID chunein")
            .setItems(names) { _, idx ->
                val acc = accounts[idx]
                openAddContact(phoneNumber, acc.type, acc.name)
            }
            .show()
    }

    private fun openAddContact(phoneNumber: String, accountType: String?, accountName: String?) {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
            if (accountType != null && accountName != null) {
                putExtra(ContactsContract.Intents.Insert.ACCOUNT_TYPE, accountType)
                putExtra(ContactsContract.Intents.Insert.ACCOUNT_NAME, accountName)
            }
        }
        startActivity(intent)
    }

    private fun makeCall(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
            startActivity(intent)
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), CALL_PERMISSION_CODE)
        }
    }
}
