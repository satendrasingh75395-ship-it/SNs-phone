package com.sns.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryRow(
    val id: String,
    val dateTime: String,
    val detail: String,
    val color: Int
)

class CallHistoryActivity : AppCompatActivity() {

    private val historyList = mutableListOf<HistoryRow>()
    private val selectedIds = mutableSetOf<String>()
    private var isSelectionMode = false

    private lateinit var rv: RecyclerView
    private lateinit var adapter: HistoryAdapter
    private lateinit var layoutNormalHeader: LinearLayout
    private lateinit var layoutSelectionHeader: LinearLayout
    private lateinit var layoutBottomActions: LinearLayout
    private lateinit var cbSelectAll: CheckBox
    private lateinit var tvSelectedCount: TextView

    private var targetNumber: String = ""
    private var contactName: String = ""
    private val LOG_PERMISSION_CODE = 301

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call_history)

        targetNumber = intent.getStringExtra("PHONE_NUMBER") ?: ""
        contactName = intent.getStringExtra("CONTACT_NAME") ?: targetNumber

        findViewById<TextView>(R.id.tvHistoryTitle).text = contactName
        findViewById<TextView>(R.id.tvHistoryNumber).text = targetNumber

        layoutNormalHeader = findViewById(R.id.layoutNormalHeader)
        layoutSelectionHeader = findViewById(R.id.layoutSelectionHeader)
        layoutBottomActions = findViewById(R.id.layoutBottomActions)
        cbSelectAll = findViewById(R.id.cbSelectAll)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)

        findViewById<Button>(R.id.btnHistoryCall).setOnClickListener {
            val hasPerm = ContextCompat.checkSelfPermission(
                this, Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            startActivity(
                Intent(if (hasPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$targetNumber"))
            )
        }

        // Select All Checkbox लॉजिक
        cbSelectAll.setOnClickListener {
            if (cbSelectAll.isChecked) {
                selectedIds.clear()
                historyList.forEach { selectedIds.add(it.id) }
            } else {
                selectedIds.clear()
            }
            updateSelectionUI()
            adapter.notifyDataSetChanged()
        }

        // Share बटन लॉजिक
        findViewById<Button>(R.id.btnShareSelected).setOnClickListener {
            shareSelectedCalls()
        }

        // Delete बटन लॉजिक
        findViewById<Button>(R.id.btnDeleteSelected).setOnClickListener {
            if (selectedIds.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(this)
                .setTitle("Delete Calls?")
                .setMessage("क्या आप चुनी हुई ${selectedIds.size} कॉल हिस्ट्री डिलीट करना चाहते हैं?")
                .setPositiveButton("Delete") { _, _ -> deleteSelectedCalls() }
                .setNegativeButton("Cancel", null)
                .show()
        }

        rv = findViewById(R.id.rvHistory)
        rv.layoutManager = LinearLayoutManager(this)
        adapter = HistoryAdapter()
        rv.adapter = adapter

        checkPermissionAndLoad()
    }

    private fun checkPermissionAndLoad() {
        val readOk = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        val writeOk = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        if (readOk && writeOk) {
            loadHistoryForNumber(targetNumber)
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG),
                LOG_PERMISSION_CODE
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOG_PERMISSION_CODE &&
            grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            loadHistoryForNumber(targetNumber)
        }
    }

    private fun loadHistoryForNumber(numberFilter: String) {
        historyList.clear()
        val cleanTarget = numberFilter.filter { it.isDigit() }.takeLast(10)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        val df = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        val cursor = contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.TYPE
            ),
            null, null,
            "${CallLog.Calls.DATE} DESC"
        )
        cursor?.use {
            val idIdx = it.getColumnIndex(CallLog.Calls._ID)
            val numIdx = it.getColumnIndex(CallLog.Calls.NUMBER)
            val dateIdx = it.getColumnIndex(CallLog.Calls.DATE)
            val durIdx = it.getColumnIndex(CallLog.Calls.DURATION)
            val typeIdx = it.getColumnIndex(CallLog.Calls.TYPE)

            while (it.moveToNext()) {
                val id = it.getString(idIdx) ?: continue
                val num = it.getString(numIdx) ?: ""
                val cleanNum = num.filter { c -> c.isDigit() }.takeLast(10)
                if (cleanTarget.isNotEmpty() && cleanNum != cleanTarget) continue

                val dateStr = df.format(Date(it.getLong(dateIdx)))
                val secs = it.getLong(durIdx)
                val durStr = "${secs / 60} mins ${secs % 60} secs"
                val type = it.getInt(typeIdx)

                val (typeText, color) = when (type) {
                    CallLog.Calls.INCOMING_TYPE -> "Incoming call" to Color.parseColor("#1C1C1C")
                    CallLog.Calls.OUTGOING_TYPE -> "Outgoing call" to Color.parseColor("#1CB85C")
                    CallLog.Calls.MISSED_TYPE -> "Missed call" to Color.parseColor("#D93025")
                    CallLog.Calls.REJECTED_TYPE -> "Rejected call" to Color.parseColor("#D93025")
                    else -> "Call" to Color.parseColor("#757575")
                }

                historyList.add(HistoryRow(id, dateStr, "$typeText / $durStr", color))
            }
        }
        adapter.notifyDataSetChanged()
    }

    private fun shareSelectedCalls() {
        val selectedRows = historyList.filter { selectedIds.contains(it.id) }
        if (selectedRows.isEmpty()) return

        val text = buildString {
            append("Call History - $contactName ($targetNumber)\n\n")
            selectedRows.forEach {
                append("${it.dateTime}\n${it.detail}\n\n")
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(shareIntent, "Share Call History"))
    }

    private fun deleteSelectedCalls() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "डिलीट करने के लिए कॉल लॉग परमिशन दें", Toast.LENGTH_SHORT).show()
            return
        }
        selectedIds.forEach { id ->
            contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID}=?",
                arrayOf(id)
            )
        }
        Toast.makeText(this, "${selectedIds.size} कॉल डिलीट हो गईं", Toast.LENGTH_SHORT).show()
        selectedIds.clear()
        isSelectionMode = false
        updateSelectionUI()
        loadHistoryForNumber(targetNumber)
    }

    private fun updateSelectionUI() {
        if (isSelectionMode) {
            layoutNormalHeader.visibility = View.GONE
            layoutSelectionHeader.visibility = View.VISIBLE
            layoutBottomActions.visibility = View.VISIBLE
            tvSelectedCount.text = "${selectedIds.size} selected"
            cbSelectAll.isChecked = historyList.isNotEmpty() && selectedIds.size == historyList.size
        } else {
            layoutNormalHeader.visibility = View.VISIBLE
            layoutSelectionHeader.visibility = View.GONE
            layoutBottomActions.visibility = View.GONE
            cbSelectAll.isChecked = false
        }
    }

    override fun onBackPressed() {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedIds.clear()
            updateSelectionUI()
            adapter.notifyDataSetChanged()
        } else {
            super.onBackPressed()
        }
    }

    inner class HistoryAdapter : RecyclerView.Adapter<HistoryAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val cbSelect: CheckBox = view.findViewById(R.id.cbSelectRow)
            val t1: TextView = view.findViewById(R.id.tvRowDateTime)
            val t2: TextView = view.findViewById(R.id.tvRowDetail)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_history_row, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val row = historyList[position]
            holder.t1.text = row.dateTime
            holder.t2.text = row.detail
            holder.t2.setTextColor(row.color)

            val isSelected = selectedIds.contains(row.id)
            holder.cbSelect.visibility = if (isSelectionMode) View.VISIBLE else View.GONE
            holder.cbSelect.isChecked = isSelected
            holder.itemView.setBackgroundColor(
                if (isSelected) Color.parseColor("#E3F2FD") else Color.WHITE
            )

            // 1-2 सेकंड दबाए रखने (Long Press) पर Checkbox + Select All + Share/Delete खुलेंगे
            holder.itemView.setOnLongClickListener {
                if (!isSelectionMode) {
                    isSelectionMode = true
                }
                toggleSelection(row.id)
                true
            }

            // Selection Mode में एक-एक करके टैप करें
            holder.itemView.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(row.id)
                }
            }
        }

        private fun toggleSelection(id: String) {
            if (selectedIds.contains(id)) {
                selectedIds.remove(id)
                if (selectedIds.isEmpty()) isSelectionMode = false
            } else {
                selectedIds.add(id)
            }
            updateSelectionUI()
            notifyDataSetChanged()
        }

        override fun getItemCount() = historyList.size
    }
}


