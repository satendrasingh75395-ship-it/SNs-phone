
package com.sns.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
class MainActivity : ComponentActivity()
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

data class CallLogEntry(val id: String, val number: String, val name: String, val type: Int)
data class ContactEntry(val id: String, val name: String, val number: String)

class MainActivity : ComponentActivity()

    private val requestPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            promptDefaultDialer()
        }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        ContactSaveHelper.onPhotoPicked(uri)
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        ContactSaveHelper.onRingtonePicked(this, uri)
    }

    fun openAddContact(number: String) {
        ContactSaveHelper.showAddContactDialog(
            this,
            number,
            photoPickerLauncher,
            ringtonePickerLauncher
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestPermissions.launch(
            arrayOf(
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.WRITE_CALL_LOG,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.WRITE_CONTACTS,
                Manifest.permission.SEND_SMS
            )
        )

        setContent {
            SNSDialerSamsungStyleUI()
        }
    }

    private fun promptDefaultDialer() {
        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        if (telecomManager.defaultDialerPackage != packageName) {
            val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            }
            startActivity(intent)
        }
    }
}

@Composable
fun SNSDialerSamsungStyleUI() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Keypad, 1=Recents, 2=Contacts
    var dialedNumber by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var callLogs by remember { mutableStateOf(loadCallLogs(context)) }
    var contacts by remember { mutableStateOf(loadContacts(context)) }

    // Dual-SIM selection state
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }
    var availableSims by remember { mutableStateOf<List<PhoneAccountHandle>>(emptyList()) }

    val onInitiateCall: (String) -> Unit = { number ->
        val sims = getCallCapablePhoneAccounts(context)
        if (sims.size > 1) {
            availableSims = sims
            pendingCallNumber = number
        } else {
            placeCall(context, number, sims.firstOrNull())
        }
    }

    Scaffold(
        containerColor = Color(0xFF0A0F0D),
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF101714)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dialpad, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_keypad)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.Black,
                        selectedTextColor = Color(0xFF39FF14),
                        indicatorColor = Color(0xFF39FF14),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        callLogs = loadCallLogs(context)
                    },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_recents)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.Black,
                        selectedTextColor = Color(0xFF39FF14),
                        indicatorColor = Color(0xFF39FF14),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        contacts = loadContacts(context)
                    },
                    icon = { Icon(Icons.Default.People, contentDescription = null) },
                    label = { Text(stringResource(R.string.tab_contacts)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.Black,
                        selectedTextColor = Color(0xFF39FF14),
                        indicatorColor = Color(0xFF39FF14),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (selectedTab) {
                0 -> {
                    // Keypad Tab
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                color = Color(0xFF39FF14),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = {
                                callLogs = loadCallLogs(context)
                                contacts = loadContacts(context)
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                            }
                        }

                        val matching = if (dialedNumber.isEmpty()) callLogs.take(5) else callLogs.filter {
                            it.number.contains(dialedNumber) || it.name.contains(dialedNumber, ignoreCase = true)
                        }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            items(matching, key = { it.id }) { entry ->
                                SwipeableCallLogItem(
                                    entry = entry,
                                    onCall = { onInitiateCall(entry.number) },
                                    onMessage = {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:${entry.number}")))
                                    },
                                    onSave = {
                                        (context as? MainActivity)?.openAddContact(entry.number)
                                    },
                                    onDelete = {
                                        deleteCallLogEntry(context, entry.id)
                                        callLogs = loadCallLogs(context)
                                        Toast.makeText(context, context.getString(R.string.deleted), Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }

                        // Fixed Samsung-style Keypad
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF101714), RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = {
                                    if (dialedNumber.isNotEmpty()) {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("number", dialedNumber))
                                        Toast.makeText(context, context.getString(R.string.copied), Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF39FF14))
                                }

                                Text(
                                    text = dialedNumber,
                                    color = Color.White,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )

                                IconButton(onClick = {
                                    if (dialedNumber.isNotEmpty()) dialedNumber = dialedNumber.dropLast(1)
                                }) {
                                    Icon(Icons.Default.Backspace, contentDescription = null, tint = Color.LightGray)
                                }
                            }

                            val keys = listOf(
                                listOf("1", "2", "3"),
                                listOf("4", "5", "6"),
                                listOf("7", "8", "9"),
                                listOf("*", "0", "#")
                            )
                            keys.forEach { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    row.forEach { digit ->
                                        Box(
                                            modifier = Modifier
                                                .size(66.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1C2822))
                                                .clickable { dialedNumber += digit },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(digit, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            FloatingActionButton(
                                onClick = { if (dialedNumber.isNotEmpty()) onInitiateCall(dialedNumber) },
                                containerColor = Color(0xFF39FF14),
                                shape = CircleShape,
                                modifier = Modifier.size(68.dp)
                            ) {
                                Icon(
                                    Icons.Default.Call,
                                    contentDescription = stringResource(R.string.call_action),
                                    tint = Color.Black,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }
                1 -> {
                    // Recents Tab
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.tab_recents),
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(8.dp)
                        )
                        if (callLogs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.no_recents), color = Color.Gray)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(callLogs, key = { it.id }) { entry ->
                                    SwipeableCallLogItem(
                                        entry = entry,
                                        onCall = { onInitiateCall(entry.number) },
                                        onMessage = {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:${entry.number}")))
                                        },
                                        onSave = {
                                            (context as? MainActivity)?.openAddContact(entry.number)
                                        },
                                        onDelete = {
                                            deleteCallLogEntry(context, entry.id)
                                            callLogs = loadCallLogs(context)
                                            Toast.makeText(context, context.getString(R.string.deleted), Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // Contacts Tab
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.search_hint), color = Color.Gray) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF39FF14),
                                unfocusedBorderColor = Color(0xFF2B3A33),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                        val filtered = if (searchQuery.isEmpty()) contacts else contacts.filter {
                            it.name.contains(searchQuery, ignoreCase = true) || it.number.contains(searchQuery)
                        }
                        if (filtered.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.no_contacts), color = Color.Gray)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(filtered, key = { it.id }) { contact ->
                                    SwipeableCallLogItem(
                                        entry = CallLogEntry(contact.id, contact.number, contact.name, 0),
                                        onCall = { onInitiateCall(contact.number) },
                                        onMessage = {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:${contact.number}")))
                                        },
                                        onSave = {},
                                        onDelete = {}
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dual-SIM Selection Pop-up Dialog
    if (pendingCallNumber != null && availableSims.isNotEmpty()) {
        val numberToCall = pendingCallNumber!!
        AlertDialog(
            onDismissRequest = { pendingCallNumber = null },
            containerColor = Color(0xFF151E1A),
            titleContentColor = Color(0xFF39FF14),
            title = {
                Text(
                    text = stringResource(R.string.sim_select),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = numberToCall,
                        color = Color.LightGray,
                        fontSize = 15.sp
                    )
                    availableSims.forEachIndexed { index, accountHandle ->
                        val simLabel = getSimDisplayName(context, accountHandle, index + 1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E2B25))
                                .clickable {
                                    pendingCallNumber = null
                                    placeCall(context, numberToCall, accountHandle)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.SimCard,
                                contentDescription = null,
                                tint = Color(0xFF39FF14),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = simLabel,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingCallNumber = null }) {
                    Text(stringResource(R.string.close), color = Color.LightGray)
                }
            }
        )
    }
}

@Composable
fun SwipeableCallLogItem(
    entry: CallLogEntry,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    var offsetX by remember { mutableFloatStateOf(0f) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .offset { IntOffset(offsetX.roundToInt(), 0) }
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF151E1A))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            offsetX > 150f -> onCall()
                            offsetX < -150f -> onMessage()
                        }
                        offsetX = 0f
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        offsetX = (offsetX + dragAmount).coerceIn(-220f, 220f)
                    }
                )
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name.ifEmpty { entry.number },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (entry.name.isNotEmpty()) {
                Text(text = entry.number, color = Color.Gray, fontSize = 13.sp)
            }
        }
        Row {
            if (entry.name.isEmpty()) {
                IconButton(onClick = onSave) {
                    Icon(
                        Icons.Default.PersonAdd,
                        contentDescription = stringResource(R.string.save_contact),
                        tint = Color(0xFF39FF14),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete),
                    tint = Color(0xFFFF5252),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@SuppressLint("MissingPermission")
fun getCallCapablePhoneAccounts(context: Context): List<PhoneAccountHandle> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    return telecomManager.callCapablePhoneAccounts ?: emptyList()
}

fun getSimDisplayName(context: Context, handle: PhoneAccountHandle, fallbackIndex: Int): String {
    val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    val label = telecomManager.getPhoneAccount(handle)?.label?.toString()
    return if (!label.isNullOrBlank()) "SIM $fallbackIndex - $label" else "SIM $fallbackIndex"
}

fun placeCall(context: Context, number: String, phoneAccountHandle: PhoneAccountHandle? = null) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).apply {
            if (phoneAccountHandle != null) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccountHandle)
            }
        }
        context.startActivity(intent)
    }
}

@SuppressLint("Range")
fun loadCallLogs(context: Context): List<CallLogEntry> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val list = mutableListOf<CallLogEntry>()
    val cursor = context.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE),
        null, null, "${CallLog.Calls.DATE} DESC"
    )
    cursor?.use {
        var count = 0
        while (it.moveToNext() && count < 50) {
            val id = it.getString(it.getColumnIndex(CallLog.Calls._ID))
            val number = it.getString(it.getColumnIndex(CallLog.Calls.NUMBER)) ?: ""
            val name = it.getString(it.getColumnIndex(CallLog.Calls.CACHED_NAME)) ?: ""
            val type = it.getInt(it.getColumnIndex(CallLog.Calls.TYPE))
            list.add(CallLogEntry(id, number, name, type))
            count++
        }
    }
    return list
}

@SuppressLint("Range")
fun loadContacts(context: Context): List<ContactEntry> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
        return emptyList()
    }
    val list = mutableListOf<ContactEntry>()
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        null, null, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
    )
    cursor?.use {
        while (it.moveToNext()) {
            val id = it.getString(it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID))
            val name = it.getString(it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)) ?: ""
            val number = it.getString(it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)) ?: ""
            list.add(ContactEntry(id, name, number, null))
            
        }
    }
    return list
}

fun deleteCallLogEntry(context: Context, id: String) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
        context.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} = ?", arrayOf(id))
    }
}




