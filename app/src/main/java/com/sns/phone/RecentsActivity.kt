package com.sns.phone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

data class CallLogItem(val id: String, val nameOrNumber: String, val number: String)

class RecentsActivity : Activity() {

    private lateinit var rvCallLogs: RecyclerView
    private lateinit var btnDeleteSelected: Button
    private lateinit var tvTitle: TextView
    private val callList = mutableListOf<CallLogItem>()
    private val selectedIds = mutableSetOf<String>()
    private var isSelectionMode = false
    private var expandedPosition = -1
    private lateinit var adapter: CallLogAdapter

    private val PERMISSION_REQUEST_CODE = 201

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recents)

        findViewById<Button>(R.id.navKeypad).setOnClickListener {
            startActivity(Intent(this, DialerActivity::class.java))
        }
        findViewById<Button>(R.id.navContacts).setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
        }

        rvCallLogs = findViewById(R.id.rvCallLogs)
        btnDeleteSelected = findViewById(R.id.btnDeleteSelected)
        tvTitle = findViewById(R.id.tvRecentsTitle)

        adapter = CallLogAdapter()
        rvCallLogs.layoutManager = LinearLayoutManager(this)
        rvCallLogs.adapter = adapter

        checkPermissionsAndLoad()
        attachSwipeToCallAndMessage()

        btnDeleteSelected.setOnClickListener {
            if (selectedIds.isNotEmpty()) {
                AlertDialog.Builder(this)
                    .setTitle("Delete Calls?")
                    .setMessage("क्या आप चुने गए ${selectedIds.size} नंबर कॉल हिस्ट्री से डिलीट करना चाहते हैं?")
                    .setPositiveButton("Delete") { _, _ -> deleteSelectedLogs() }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun checkPermissionsAndLoad() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val readGranted = checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
            val writeGranted = checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED
            if (readGranted && writeGranted) {
                loadCallLogs()
            } else {
                requestPermissions(
                    arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG),
                    PERMISSION_REQUEST_CODE
                )
            }
        } else {
            loadCallLogs()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE &&
            grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            loadCallLogs()
        } else {
            Toast.makeText(this, "कॉल हिस्ट्री देखने के लिए परमिशन ज़रूरी है", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadCallLogs() {
        callList.clear()
        val cursor = contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls._ID, CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER),
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )
        cursor?.use {
            val idIdx = it.getColumnIndex(CallLog.Calls._ID)
            val nameIdx = it.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val numIdx = it.getColumnIndex(CallLog.Calls.NUMBER)
            while (it.moveToNext()) {
                val id = it.getString(idIdx)
                val name = it.getString(nameIdx)
                val number = it.getString(numIdx) ?: ""
                val display = if (!name.isNullOrEmpty()) name else number
                callList.add(CallLogItem(id, display, number))
            }
        }
        adapter.notifyDataSetChanged()
    }

    private fun deleteSelectedLogs() {
        selectedIds.forEach { id ->
            contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID}=?", arrayOf(id))
        }
        Toast.makeText(this, "${selectedIds.size} नंबर डिलीट हो गए", Toast.LENGTH_SHORT).show()
        selectedIds.clear()
        isSelectionMode = false
        expandedPosition = -1
        updateHeader()
        loadCallLogs()
    }

    private fun updateHeader() {
        if (isSelectionMode) {
            tvTitle.text = "${selectedIds.size} Selected"
            btnDeleteSelected.visibility = View.VISIBLE
            btnDeleteSelected.text = "Delete (${selectedIds.size})"
        } else {
            tvTitle.text = "Recents"
            btnDeleteSelected.visibility = View.GONE
        }
    }

    private fun attachSwipeToCallAndMessage() {
        val swipeCallback = object : ItemTouchHelper.SimpleCallback(
            0,
            ItemTouchHelper.RIGHT or ItemTouchHelper.LEFT
        ) {
            private val greenBg = ColorDrawable(Color.parseColor("#1CB85C"))
            private val blueBg = ColorDrawable(Color.parseColor("#2196F3"))

            override fun onMove(
                rv: RecyclerView,
                vh: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ) = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val pos = viewHolder.adapterPosition
                if (pos == RecyclerView.NO_POSITION) return
                val number = callList[pos].number

                if (direction == ItemTouchHelper.RIGHT) {
                    val hasCallPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                    } else {
                        true
                    }
                    val callIntent = Intent(
                        if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL,
                        Uri.parse("tel:$number")
                    )
                    startActivity(callIntent)
                } else if (direction == ItemTouchHelper.LEFT) {
                    val smsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("smsto:$number"))
                    startActivity(smsIntent)
                }

                adapter.notifyItemChanged(pos)
            }

            override fun onChildDraw(
                c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                val itemView = vh.itemView
                if (dX > 0) {
                    greenBg.setBounds(itemView.left, itemView.top, itemView.left + dX.toInt(), itemView.bottom)
                    greenBg.draw(c)
                } else if (dX < 0) {
                    blueBg.setBounds(itemView.right + dX.toInt(), itemView.top, itemView.right, itemView.bottom)
                    blueBg.draw(c)
                }
                super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
            }
        }

        ItemTouchHelper(swipeCallback).attachToRecyclerView(rvCallLogs)
    }

    inner class CallLogAdapter : RecyclerView.Adapter<CallLogAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tvNameOrNumber)
            val tvPhone: TextView = view.findViewById(R.id.tvPhoneNumber)
            val layoutExpanded: View = view.findViewById(R.id.layoutExpanded)
            val btnCall: Button = view.findViewById(R.id.btnActionCall)
            val btnMsg: Button = view.findViewById(R.id.btnActionMsg)
            val btnVideo: Button = view.findViewById(R.id.btnActionVideo)
            val btnInfo: Button = view.findViewById(R.id.btnActionInfo)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_call_log_expandable, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = callList[position]
            holder.tvName.text = item.nameOrNumber
            holder.tvPhone.text = "Mobile ${item.number}"

            val isExpanded = position == expandedPosition && !isSelectionMode
            holder.layoutExpanded.visibility = if (isExpanded) View.VISIBLE else View.GONE

            holder.itemView.setBackgroundColor(
                if (selectedIds.contains(item.id)) Color.parseColor("#E3F2FD") else Color.WHITE
            )

            holder.itemView.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(item.id)
                } else {
                    expandedPosition = if (isExpanded) -1 else position
                    notifyDataSetChanged()
                }
            }

            holder.itemView.setOnLongClickListener {
                isSelectionMode = true
                expandedPosition = -1
                toggleSelection(item.id)
                true
            }

            holder.btnCall.setOnClickListener {
                val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                startActivity(
                    Intent(if (hasPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:${item.number}"))
                )
            }
            holder.btnMsg.setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("smsto:${item.number}")))
            }
            holder.btnVideo.setOnClickListener {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.number}")))
            }
            holder.btnInfo.setOnClickListener {
                val intent = Intent(this@RecentsActivity, CallHistoryActivity::class.java).apply {
                    putExtra("CONTACT_NAME", item.nameOrNumber)
                    putExtra("PHONE_NUMBER", item.number)
                }
                startActivity(intent)
                Toast.makeText(this@RecentsActivity, "Number: ${item.number}", Toast.LENGTH_SHORT).show()
            }
        }

        private fun toggleSelection(id: String) {
            if (selectedIds.contains(id)) {
                selectedIds.remove(id)
                if (selectedIds.isEmpty()) isSelectionMode = false
            } else {
                selectedIds.add(id)
            }
            updateHeader()
            notifyDataSetChanged()
        }

        override fun getItemCount() = callList.size
    }
}

 
