package com.example.myapp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

data class ContactItem(val id: String, val lookupKey: String, val name: String, val number: String)

class ContactsActivity : AppCompatActivity() {

    private lateinit var rvContacts: RecyclerView
    private lateinit var btnDeleteSelected: Button
    private lateinit var tvTitle: TextView
    private val contactList = mutableListOf<ContactItem>()
    private val selectedItems = mutableSetOf<ContactItem>()
    private var isSelectionMode = false
    private lateinit var adapter: ContactAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // आप activity_recents.xml जैसा ही layout इस्तेमाल कर सकते हैं
        setContentView(R.layout.activity_recents)

        rvContacts = findViewById(R.id.rvCallLogs)
        btnDeleteSelected = findViewById(R.id.btnDeleteSelected)
        tvTitle = findViewById(R.id.tvRecentsTitle)
        tvTitle.text = "Contacts"

        adapter = ContactAdapter()
        rvContacts.layoutManager = LinearLayoutManager(this)
        rvContacts.adapter = adapter

        checkPermissionsAndLoad()

        btnDeleteSelected.setOnClickListener {
            if (selectedItems.isNotEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("Delete Contacts?")
                    .setMessage("क्या आप चुने गए ${selectedItems.size} कांटेक्ट डिलीट करना चाहते हैं?")
                    .setPositiveButton("Delete") { _, _ -> deleteSelectedContacts() }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun checkPermissionsAndLoad() {
        val read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (read && write) {
            loadContacts()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
                301
            )
        }
    }

    private fun loadContacts() {
        contactList.clear()
        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )
        cursor?.use {
            val idIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val keyIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
            val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                contactList.add(
                    ContactItem(
                        it.getString(idIdx),
                        it.getString(keyIdx),
                        it.getString(nameIdx) ?: "Unknown",
                        it.getString(numIdx) ?: ""
                    )
                )
            }
        }
        adapter.notifyDataSetChanged()
    }

    private fun deleteSelectedContacts() {
        selectedItems.forEach { item ->
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, item.lookupKey)
            contentResolver.delete(uri, null, null)
        }
        Toast.makeText(this, "${selectedItems.size} कांटेक्ट डिलीट हो गए", Toast.LENGTH_SHORT).show()
        selectedItems.clear()
        isSelectionMode = false
        updateHeader()
        loadContacts()
    }

    private fun updateHeader() {
        if (isSelectionMode) {
            tvTitle.text = "${selectedItems.size} Selected"
            btnDeleteSelected.visibility = View.VISIBLE
            btnDeleteSelected.text = "Delete (${selectedItems.size})"
        } else {
            tvTitle.text = "Contacts"
            btnDeleteSelected.visibility = View.GONE
        }
    }

    inner class ContactAdapter : RecyclerView.Adapter<ContactAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(android.R.id.text1)
            val tvNumber: TextView = view.findViewById(android.R.id.text2)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(android.R.layout.simple_list_item_2, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = contactList[position]
            holder.tvName.text = item.name
            holder.tvNumber.text = item.number
            holder.itemView.setBackgroundColor(
                if (selectedItems.contains(item)) Color.parseColor("#E3F2FD") else Color.WHITE
            )

            // Long press (1-2 सेकंड दबाकर रखने) पर Multi-Delete Mode
            holder.itemView.setOnLongClickListener {
                isSelectionMode = true
                toggleSelection(item)
                true
            }

            holder.itemView.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(item)
                }
            }
        }

        private fun toggleSelection(item: ContactItem) {
            if (selectedItems.contains(item)) {
                selectedItems.remove(item)
                if (selectedItems.isEmpty()) isSelectionMode = false
            } else {
                selectedItems.add(item)
            }
            updateHeader()
            notifyDataSetChanged()
        }

        override fun getItemCount() = contactList.size
    }
}



