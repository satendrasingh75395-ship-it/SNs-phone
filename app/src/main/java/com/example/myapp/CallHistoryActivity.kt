package com.example.myapp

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
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryRow(val dateTime: String, val detail: String, val color: Int)

class CallHistoryActivity : AppCompatActivity() {

    private val historyList = mutableListOf<HistoryRow>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call_history)

        val number = intent.getStringExtra("PHONE_NUMBER") ?: ""
        val name = intent.getStringExtra("CONTACT_NAME") ?: number

        findViewById<TextView>(R.id.tvHistoryTitle).text = name
        findViewById<TextView>(R.id.tvHistoryNumber).text = number

        findViewById<Button>(R.id.btnHistoryCall).setOnClickListener {
            val hasPerm = ContextCompat.checkSelfPermission(
                this, Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            startActivity(
                Intent(if (hasPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$number"))
            )
        }

        val rv = findViewById<RecyclerView>(R.id.rvHistory)
        rv.layoutManager = LinearLayoutManager(this)
        loadHistoryForNumber(number)
        rv.adapter = HistoryAdapter()
    }

    private fun loadHistoryForNumber(targetNumber: String) {
        historyList.clear()
        val cleanTarget = targetNumber.filter { it.isDigit() }.takeLast(10)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        val df = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        val cursor = contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.TYPE),
            null, null,
            "${CallLog.Calls.DATE} DESC"
        )
        cursor?.use {
            val numIdx = it.getColumnIndex(CallLog.Calls.NUMBER)
            val dateIdx = it.getColumnIndex(CallLog.Calls.DATE)
            val durIdx = it.getColumnIndex(CallLog.Calls.DURATION)
            val typeIdx = it.getColumnIndex(CallLog.Calls.TYPE)
            while (it.moveToNext()) {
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

                historyList.add(HistoryRow(dateStr, "$typeText / $durStr", color))
            }
        }
    }

    inner class HistoryAdapter : RecyclerView.Adapter<HistoryAdapter.VH>() {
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
            val row = historyList[position]
            holder.t1.text = row.dateTime
            holder.t2.text = row.detail
            holder.t2.setTextColor(row.color)
        }

        override fun getItemCount() = historyList.size
    }
}


