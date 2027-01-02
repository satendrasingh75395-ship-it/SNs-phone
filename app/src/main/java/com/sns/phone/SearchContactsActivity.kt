package com.sns.phone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

data class SearchContact(val name: String, val number: String)

class SearchContactsActivity : Activity() {

    private val allContacts = mutableListOf<SearchContact>()
    private val filteredContacts = mutableListOf<SearchContact>()
    private lateinit var adapter: SearchAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search_contacts)

        val etSearch = findViewById<EditText>(R.id.etSearch)
        val rv = findViewById<RecyclerView>(R.id.rvSearchResults)

        adapter = SearchAdapter()
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        loadAllContacts()

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterContacts(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun loadAllContacts() {
        allContacts.clear()
        val hasReadPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!hasReadPerm) {
            return
        }
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )
        cursor?.use {
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                allContacts.add(
                    SearchContact(
                        it.getString(nameIdx) ?: "Unknown",
                        it.getString(numIdx) ?: ""
                    )
                )
            }
        }
        filteredContacts.clear()
        filteredContacts.addAll(allContacts)
        adapter.notifyDataSetChanged()
    }

    private fun filterContacts(query: String) {
        val q = query.trim().lowercase()
        filteredContacts.clear()
        if (q.isEmpty()) {
            filteredContacts.addAll(allContacts)
        } else {
            val qDigits = q.filter { it.isDigit() }
            allContacts.forEach { contact ->
                val nameMatch = contact.name.lowercase().contains(q)
                val numDigits = contact.number.filter { it.isDigit() }
                val numberMatch = qDigits.isNotEmpty() && numDigits.contains(qDigits)
                if (nameMatch || numberMatch) {
                    filteredContacts.add(contact)
                }
            }
        }
        adapter.notifyDataSetChanged()
    }

    private fun showActionPopup(contact: SearchContact) {
        val options = arrayOf("Call ${contact.number}", "View Full Call History")
        AlertDialog.Builder(this)
            .setTitle(contact.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                        } else {
                            true
                        }
                        startActivity(
                            Intent(if (hasPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:${contact.number}"))
                        )
                    }
                    1 -> {
                        val intent = Intent(this, CallHistoryActivity::class.java).apply {
                            putExtra("CONTACT_NAME", contact.name)
                            putExtra("PHONE_NUMBER", contact.number)
                        }
                        startActivity(intent)
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    inner class SearchAdapter : RecyclerView.Adapter<SearchAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val t1: TextView = view.findViewById(android.R.id.text1)
            val t2: TextView = view.findViewById(android.R.id.text2)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(android.R.layout.simple_list_item_2, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val c = filteredContacts[position]
            holder.t1.text = c.name
            holder.t2.text = c.number
            holder.itemView.setOnClickListener { showActionPopup(c) }
        }

        override fun getItemCount() = filteredContacts.size
    }
}


 
