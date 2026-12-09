package com.sns.phone
import androidx.compose.foundation.isSystemInDarkTheme
import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.app.role.RoleManager
import android.content.Context
import android.graphics.Color
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.text.DateFormat
import java.util.Date

data class SNSCall(
    val id: Long,
    val name: String,
    val number: String,
    val type: Int,
    val date: Long,
    val duration: Long
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val roleManager = getSystemService(RoleManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 29 &&
            roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
            !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        ) {
            startActivityForResult(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER), 100
            )
        }

        setContent { SNSPhoneApp() }
    }
}

@Composable
fun SNSPhoneApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("sns_phone_settings", Context.MODE_PRIVATE)
    }

    var themeMode by remember { mutableStateOf(prefs.getString("theme", "System") ?: "System") }
    var wallpaper by remember { mutableIntStateOf(prefs.getInt("wallpaper", 0)) }
    var autoRecording by remember { mutableStateOf(prefs.getBoolean("auto_record", false)) }
    var consent by remember { mutableStateOf(prefs.getBoolean("consent", false)) }

    val systemDark = isSystemInDarkTheme()
    val dark = themeMode == "Dark" || (themeMode == "System" && systemDark)

    val colors = listOf(
        MaterialTheme.colorScheme.surface,
        androidx.compose.ui.graphics.Color(0xFF172554),
        androidx.compose.ui.graphics.Color(0xFF14532D),
        androidx.compose.ui.graphics.Color(0xFF581C87),
        androidx.compose.ui.graphics.Color(0xFF7F1D1D),
        androidx.compose.ui.graphics.Color(0xFF27272A)
    )
    val wallpaperColor = colors[wallpaper.coerceIn(0, colors.lastIndex)]

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            PhoneHome(
                themeMode = themeMode,
                onTheme = {
                    themeMode = it
                    prefs.edit().putString("theme", it).apply()
                },
                wallpaper = wallpaper,
                onWallpaper = {
                    wallpaper = it
                    prefs.edit().putInt("wallpaper", it).apply()
                },
                wallpaperColor = wallpaperColor,
                autoRecording = autoRecording,
                onAutoRecording = {
                    autoRecording = it
                    prefs.edit().putBoolean("auto_record", it).apply()
                },
                consent = consent,
                onConsent = {
                    consent = it
                    prefs.edit().putBoolean("consent", it).apply()
                }
            )
        }
    }
}

@Composable
fun PhoneHome(
    themeMode: String,
    onTheme: (String) -> Unit,
    wallpaper: Int,
    onWallpaper: (Int) -> Unit,
    wallpaperColor: androidx.compose.ui.graphics.Color,
    autoRecording: Boolean,
    onAutoRecording: (Boolean) -> Unit,
    consent: Boolean,
    onConsent: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf("Keypad") }
    var number by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var calls by remember { mutableStateOf(emptyList<SNSCall>()) }
    var contacts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var selectedNumber by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var showPrivacy by remember { mutableStateOf(false) }
    var showDeleteAll by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var recordings by remember { mutableStateOf(emptyList<File>()) }
    var playingFile by remember { mutableStateOf<String?>(null) }

    val recordingDir = remember {
        File(context.getExternalFilesDir(null), "SNSRecordings").apply { mkdirs() }
    }

    fun refreshCalls() {
        val result = mutableListOf<SNSCall>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            calls = emptyList()
            return
        }
        try {
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls._ID, CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
                    CallLog.Calls.DATE, CallLog.Calls.DURATION
                ),
                null, null, "${CallLog.Calls.DATE} DESC"
            )
            cursor?.use {
                while (it.moveToNext()) {
                    val id = it.getLong(0)
                    val num = it.getString(1) ?: ""
                    val name = it.getString(2) ?: num
                    result.add(
                        SNSCall(
                            id, name, num, it.getInt(3),
                            it.getLong(4), it.getLong(5)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            message = "Call history पढ़ने की अनुमति नहीं मिली।"
        }
        calls = result
    }

    fun refreshContacts() {
        val result = mutableListOf<Pair<String, String>>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            contacts = emptyList()
            return
        }
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ), null, null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use {
                while (it.moveToNext()) {
                    result.add((it.getString(0) ?: "") to (it.getString(1) ?: ""))
                }
            }
        } catch (_: Exception) {
            message = "Contacts पढ़ने में समस्या हुई।"
        }
        contacts = result
    }

    fun refreshRecordings() {
        recordings = recordingDir.listFiles()
            ?.filter { it.isFile && it.extension == "m4a" }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshCalls()
        refreshContacts()
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.WRITE_CALL_LOG,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.RECORD_AUDIO
            )
        )
        refreshRecordings()
    }

    fun makeCall(value: String) {
        if (value.isBlank()) return
        try {
            val uri = Uri.parse("tel:${Uri.encode(value)}")
            val canCall = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            context.startActivity(
                Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri)
            )
        } catch (_: Exception) {
            message = "कॉल शुरू नहीं हो पाई।"
        }
    }

    fun saveContact(value: String, destination: String) {
        if (value.isBlank()) return
        try {
            val intent = Intent(
                Intent.ACTION_INSERT,
                ContactsContract.Contacts.CONTENT_URI
            ).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(ContactsContract.Intents.Insert.PHONE, value)
                putExtra(ContactsContract.Intents.Insert.PHONE_TYPE,
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                if (destination == "Google Account") {
                    putExtra(ContactsContract.RawContacts.ACCOUNT_TYPE, "com.google")
                    putExtra(ContactsContract.RawContacts.ACCOUNT_NAME, "")
                }
            }
            context.startActivity(intent)
            message = when (destination) {
                "SIM" -> "Contacts ऐप में SIM विकल्प उपलब्ध हो तो चुनें।"
                "Google Account" -> "Google Account उपलब्ध हो तो चुनें।"
                else -> "Contacts ऐप में Phone memory चुनें।"
            }
        } catch (_: Exception) {
            message = "Contact save screen नहीं खुल सकी।"
        }
    }

    fun deleteCall(call: SNSCall) {
        try {
            val uri = ContentUris.withAppendedId(CallLog.Calls.CONTENT_URI, call.id)
            context.contentResolver.delete(uri, null, null)
            refreshCalls()
            message = "Call history हटाने का अनुरोध भेजा गया।"
        } catch (_: Exception) {
            message = "Android ने Call History delete करने की अनुमति नहीं दी।"
        }
    }

    fun deleteAllCalls() {
        try {
            context.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null)
            refreshCalls()
            message = "पूरी History हटाने का अनुरोध भेजा गया।"
        } catch (_: Exception) {
            message = "पूरी History delete करने की अनुमति नहीं मिली।"
        }
    }

    fun startRecording() {
        if (!consent) {
            showPrivacy = true
            message = "Recording से पहले Consent स्वीकार करें।"
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            message = "Microphone permission दें और फिर Start दबाएँ।"
            return
        }
        try {
            val file = File(recordingDir, "SNS_${System.currentTimeMillis()}.m4a")
            val newRecorder = if (android.os.Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            newRecorder.setAudioEncodingBitRate(128000)
            newRecorder.setAudioSamplingRate(44100)
            newRecorder.setOutputFile(file.absolutePath)
            newRecorder.prepare()
            newRecorder.start()
            recorder = newRecorder
            recording = true
            paused = false
            message = "Microphone recording शुरू हुई।"
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            recording = false
            message = "Recording शुरू नहीं हुई। इस फोन में रिकॉर्डिंग सीमित हो सकती है।"
        }
    }

    fun stopRecording() {
        try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            recording = false
            paused = false
            refreshRecordings()
            message = "Recording सेव हो गई।"
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            recording = false
            paused = false
            message = "Recording सेव नहीं हो सकी।"
        }
    }

    fun togglePause() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 24) {
                if (paused) recorder?.resume() else recorder?.pause()
                paused = !paused
            } else {
                message = "इस Android version में Pause उपलब्ध नहीं है।"
            }
        } catch (_: Exception) {
            message = "Pause/Resume नहीं हो पाया।"
        }
    }

    fun playFile(file: File) {
        try {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    it.release()
                    player = null
                    playingFile = null
                }
                prepare()
                start()
            }
            playingFile = file.name
        } catch (_: Exception) {
            message = "Recording play नहीं हो सकी।"
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) { }
        player = null
        playingFile = null
    }

    Column(
        Modifier.fillMaxSize().background(wallpaperColor)
    ) {
        Text(
            "☎ SNS Phone",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(16.dp)
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Keypad", "History", "Contacts", "Recording", "Settings").forEach {
                Text(
                    it,
                    modifier = Modifier
                        .clickable {
                            tab = it
                            if (it == "History") refreshCalls()
                            if (it == "Contacts") refreshContacts()
                            if (it == "Recording") refreshRecordings()
                        }
                        .padding(6.dp),
                    color = if (tab == it) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        HorizontalDivider()

        when (tab) {
            "Keypad" -> {
                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it },
                        label = { Text("Phone Number") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(12.dp))
                    val keys = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("*", "0", "#")
                    )
                    keys.forEach { row ->
                        Row(horizontalArrangement = Arrangement.Center) {
                            row.forEach { key ->
                                Button(
                                    onClick = { number += key },
                                    modifier = Modifier.padding(5.dp).size(76.dp),
                                    shape = CircleShape
                                ) { Text(key, style = MaterialTheme.typography.titleLarge) }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.Center) {
                        OutlinedButton(onClick = {
                            if (number.isNotEmpty()) number = number.dropLast(1)
                        }) { Text("⌫") }
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { makeCall(number) }) { Text("☎ CALL") }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(onClick = { saveContact(number, "Phone") }) {
                            Text("Save")
                        }
                    }
                    TextButton(onClick = { number = "" }) { Text("Clear Number") }
                }
            }

            "History" -> {
                Column(Modifier.weight(1f).fillMaxWidth().padding(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { selectedNumber = null; refreshCalls() }) {
                            Text("All Calls")
                        }
                        OutlinedButton(onClick = { showDeleteAll = true }) {
                            Text("Delete All")
                        }
                    }
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search number/name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    val filtered = calls.filter {
                        (selectedNumber == null || it.number == selectedNumber) &&
                        (it.number.contains(search, true) || it.name.contains(search, true))
                    }
                    LazyColumn {
                        items(filtered, key = { it.id }) { call ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(call.name, style = MaterialTheme.typography.titleMedium)
                                    Text(call.number)
                                    Text(
                                        "${callTypeName(call.type)} • " +
                                        DateFormat.getDateTimeInstance().format(Date(call.date)) +
                                        " • ${call.duration} sec"
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { makeCall(call.number) }) {
                                            Text("Call Back")
                                        }
                                        TextButton(onClick = {
                                            selectedNumber = call.number
                                            search = ""
                                        }) { Text("Number History") }
                                        TextButton(onClick = { deleteCall(call) }) {
                                            Text("Delete")
                                        }
                                        TextButton(onClick = {
                                            saveContact(call.number, "Phone")
                                        }) { Text("Save") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Contacts" -> {
                Column(Modifier.weight(1f).fillMaxWidth().padding(10.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search Contacts") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { refreshContacts() }) { Text("Refresh Contacts") }
                    LazyColumn {
                        items(contacts.filter {
                            it.first.contains(search, true) || it.second.contains(search, true)
                        }) { contact ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(contact.first, style = MaterialTheme.typography.titleMedium)
                                    Text(contact.second)
                                    Row {
                                        TextButton(onClick = { makeCall(contact.second) }) {
                                            Text("Call")
                                        }
                                        TextButton(onClick = {
                                            try {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_SENDTO,
                                                        Uri.parse("smsto:${Uri.encode(contact.second)}"))
                                                )
                                            } catch (_: Exception) {
                                                message = "SMS ऐप उपलब्ध नहीं है।"
                                            }
                                        }) { Text("SMS") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Recording" -> {
                Column(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
                    Text("Recording Controls", style = MaterialTheme.typography.titleLarge)
                    Text("यह Microphone recording है; यह फोन कॉल के दोनों पक्षों को रिकॉर्ड करने की गारंटी नहीं देती।")
                    Spacer(Modifier.height(10.dp))
                    if (!recording) {
                        Button(onClick = { startRecording() }) { Text("Start Manual Recording") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { togglePause() }) {
                                Text(if (paused) "Resume" else "Pause")
                            }
                            Button(onClick = { stopRecording() }) { Text("Stop & Save") }
                        }
                        Text(if (paused) "Recording Paused" else "Recording in progress")
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Saved Recordings", style = MaterialTheme.typography.titleMedium)
                    LazyColumn {
                        items(recordings, key = { it.absolutePath }) { file ->
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(file.name)
                                    Text("${file.length() / 1024} KB")
                                    Row {
                                        TextButton(onClick = {
                                            if (playingFile == file.name) stopPlayback()
                                            else playFile(file)
                                        }) {
                                            Text(if (playingFile == file.name) "Stop" else "Play")
                                        }
                                        TextButton(onClick = {
                                            if (playingFile == file.name) stopPlayback()
                                            file.delete()
                                            refreshRecordings()
                                        }) { Text("Delete") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "Settings" -> {
                Column(Modifier.weight(1f).fillMaxWidth().padding(14.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Light", "Dark", "System").forEach {
                            FilterChip(
                                selected = themeMode == it,
                                onClick = { onTheme(it) },
                                label = { Text(it) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Keypad Wallpaper", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        colorsForWallpaper().forEachIndexed { index, color ->
                            Box(
                                Modifier.size(38.dp)
                                    .background(color, CircleShape)
                                    .clickable { onWallpaper(index) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Recording Settings", style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto Call Recording option", modifier = Modifier.weight(1f))
                        Switch(checked = autoRecording, onCheckedChange = onAutoRecording)
                    }
                    Text(
                        "Auto option अभी preference के रूप में सेव होता है। Android/OEM अनुमति के बिना यह कॉल रिकॉर्डिंग अपने-आप शुरू नहीं कर सकता।"
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Recording Consent", modifier = Modifier.weight(1f))
                        Switch(checked = consent, onCheckedChange = onConsent)
                    }
                    Text("Recording शुरू करने से पहले सभी संबंधित लोगों की सहमति लें और स्थानीय कानून का पालन करें।")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { showPrivacy = true }) { Text("Privacy & Recording Notice") }
                    TextButton(onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")))
                        } catch (_: Exception) { }
                    }) { Text("App Permissions") }
                }
            }
        }

        if (message.isNotBlank()) {
            Text(
                message,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showDeleteAll) {
        AlertDialog(
            onDismissRequest = { showDeleteAll = false },
            title = { Text("Delete all call history?") },
            text = { Text("क्या आप पूरी Call History हटाना चाहते हैं?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteAll = false
                    deleteAllCalls()
                }) { Text("Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAll = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("Privacy & Recording Consent") },
            text = {
                Text(
                    "SNS Phone आपकी कॉल हिस्ट्री और Contacts को फोन पर पढ़ता है। " +
                    "रिकॉर्डिंग इस ऐप के निजी स्टोरेज में सेव होती है। " +
                    "Recording केवल तभी शुरू करें जब सभी संबंधित लोगों की सहमति हो। " +
                    "यह सुविधा फोन कॉल के दोनों पक्षों की आवाज़ रिकॉर्ड करने की गारंटी नहीं देती।"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onConsent(true)
                    showPrivacy = false
                }) { Text("I Agree") }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacy = false }) { Text("Close") }
            }
        )
    }
}

fun callTypeName(type: Int): String = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "Incoming"
    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
    CallLog.Calls.MISSED_TYPE -> "Missed"
    CallLog.Calls.REJECTED_TYPE -> "Rejected"
    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
    else -> "Other"
}

@Composable
fun colorsForWallpaper(): List<androidx.compose.ui.graphics.Color> = listOf(
    androidx.compose.ui.graphics.Color(0xFF202124),
    androidx.compose.ui.graphics.Color(0xFF172554),
    androidx.compose.ui.graphics.Color(0xFF14532D),
    androidx.compose.ui.graphics.Color(0xFF581C87),
    androidx.compose.ui.graphics.Color(0xFF7F1D1D),
    androidx.compose.ui.graphics.Color(0xFF27272A)
)
