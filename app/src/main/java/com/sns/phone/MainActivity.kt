
package com.sns.phone

import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import android.telecom.TelecomManager
import android.telecom.PhoneAccountHandle
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.Manifest
import android.app.role.RoleManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.text.DateFormat
import java.util.Date
import androidx.compose.ui.graphics.graphicsLayer

private val Cream = Color(0xFFFFF1E9)
private val Peach = Color(0xFFF4D7CC)
private val Brown = Color(0xFF7A3E25)
private val DarkBg = Color(0xFF171514)
private val DarkCard = Color(0xFF292321)
private val Amber = Color(0xFFD59A63)
private val CallGreen = Color(0xFF159B59)

data class SNSCallRow(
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
        setContent { SNSPhoneApp() }

        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null &&
                rm.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !rm.isRoleHeld(RoleManager.ROLE_DIALER)
            ) {
                startActivityForResult(
                    rm.createRequestRoleIntent(RoleManager.ROLE_DIALER),
                    501
                )
            }
        }
    }
}

@Composable
private fun SNSPhoneApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("sns_phone", Context.MODE_PRIVATE)
    }

    var theme by remember {
        mutableStateOf(prefs.getString("theme", "Light") ?: "Light")
    }

    val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
    val dark = theme == "Dark" || (theme == "System" && sysDark)

    val scheme = if (dark) {
        darkColorScheme(
            primary = Amber,
            secondary = Amber,
            background = DarkBg,
            surface = DarkCard,
            onSurface = Color.White
        )
    } else {
        lightColorScheme(
            primary = Brown,
            secondary = Brown,
            background = Cream,
            surface = Color.White,
            onSurface = Color(0xFF241914)
        )
    }

    MaterialTheme(colorScheme = scheme) {
        Surface(
            Modifier.fillMaxSize(),
            color = scheme.background
        ) {
            SNSHome(
                dark,
                theme,
                {
                    theme = it
                    prefs.edit().putString("theme", it).apply()
                }
            )
        }
    }
}

@Composable
private fun SNSHome(
    dark: Boolean,
    theme: String,
    onTheme: (String) -> Unit
) {
    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences("sns_phone", Context.MODE_PRIVATE)
    }

    // SIM preference saved on this phone
    var simPreference by remember {
        mutableStateOf(
            prefs.getString("sim_preference", "SIM1") ?: "SIM1"
        )
    }

    var pendingSimNumber by remember {
        mutableStateOf<String?>(null)
    }

    val telecom = remember {
        context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    }

    val simAccounts = remember {
        runCatching {
            telecom.callCapablePhoneAccounts
        }.getOrDefault(emptyList())
    }

    var page by remember { mutableStateOf("Home") }
    var search by remember { mutableStateOf("") }
    var dial by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var calls by remember { mutableStateOf(emptyList<SNSCallRow>()) }
    var contacts by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var note by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var autoRec by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf(emptyList<File>()) }
    var confirmAll by remember { mutableStateOf(false) }

    val dir = remember {
        File(context.getExternalFilesDir(null), "SNSRecordings").apply {
            mkdirs()
        }
    }

    fun granted(p: String) =
        ContextCompat.checkSelfPermission(
            context,
            p
        ) == PackageManager.PERMISSION_GRANTED

    fun refreshFiles() {
        files = dir.listFiles()
            ?.filter { it.extension == "m4a" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun refreshCalls() {
        val out = mutableListOf<SNSCallRow>()

        if (granted(Manifest.permission.READ_CALL_LOG)) {
            runCatching {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(
                        CallLog.Calls._ID,
                        CallLog.Calls.NUMBER,
                        CallLog.Calls.CACHED_NAME,
                        CallLog.Calls.TYPE,
                        CallLog.Calls.DATE,
                        CallLog.Calls.DURATION
                    ),
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        out.add(
                            SNSCallRow(
                                c.getLong(0),
                                c.getString(2) ?: c.getString(1) ?: "Unknown",
                                c.getString(1) ?: "",
                                c.getInt(3),
                                c.getLong(4),
                                c.getLong(5)
                            )
                        )
                    }
                }
            }
        }

        calls = out
    }

    fun refreshContacts() {
        val out = mutableListOf<Pair<String, String>>()

        if (granted(Manifest.permission.READ_CONTACTS)) {
            runCatching {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { c ->
                    while (c.moveToNext()) {
                        out.add(
                            (c.getString(0) ?: "") to
                                (c.getString(1) ?: "")
                        )
                    }
                }
            }
        }

        contacts = out
    }

    val permissions =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            refreshCalls()
            refreshContacts()
        }

    LaunchedEffect(Unit) {
        permissions.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.WRITE_CALL_LOG,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.RECORD_AUDIO
            )
        )
        refreshFiles()
    }

    // Starts a call using the selected SIM account
    fun launchCall(
        n: String,
        account: PhoneAccountHandle? = null
    ) {
        if (n.isBlank()) return

        val action = if (
            granted(Manifest.permission.CALL_PHONE)
        ) {
            Intent.ACTION_CALL
        } else {
            Intent.ACTION_DIAL
        }

        runCatching {
            val intent = Intent(
                action,
                Uri.parse("tel:${Uri.encode(n)}")
            )

            if (account != null) {
                intent.putExtra(
                    TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,
                    account
                )
            }

            context.startActivity(intent)
        }.onFailure {
            note = "Call शुरू नहीं हुई।"
        }
    }

    // Uses SIM1, SIM2 or asks every time
    fun makeCall(n: String) {
        if (n.isBlank()) return

        if (simAccounts.size < 2) {
            launchCall(n, simAccounts.firstOrNull())
            return
        }

        when (simPreference) {
            "SIM1" -> launchCall(n, simAccounts[0])
            "SIM2" -> launchCall(n, simAccounts[1])
            else -> pendingSimNumber = n
        }
    }

    // Opens the default SMS application
    fun sendMessage(n: String) {
        if (n.isBlank()) return

        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_SENDTO,
                    Uri.parse("smsto:${Uri.encode(n)}")
                )
            )
        }.onFailure {
            note = "SMS ऐप नहीं खुला।"
        }
    }

    fun saveNumber(n: String) {
        if (n.isBlank()) return

        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_INSERT).apply {
                    type = ContactsContract.RawContacts.CONTENT_TYPE
                    putExtra(
                        ContactsContract.Intents.Insert.PHONE,
                        n
                    )
                }
            )
        }.onFailure {
            note = "Contacts ऐप नहीं खुला।"
        }
    }

    fun deleteCall(row: SNSCallRow) {
        runCatching {
            context.contentResolver.delete(
                ContentUris.withAppendedId(
                    CallLog.Calls.CONTENT_URI,
                    row.id
                ),
                null,
                null
            )
            refreshCalls()
            note = "Delete अनुरोध भेजा गया; Android इसे रोक सकता है।"
        }.onFailure {
            note = "Android ने Call Log delete करने की अनुमति नहीं दी।"
        }
    }

    fun startRecording() {
        if (!consent) {
            note = "पहले Recording Consent स्वीकार करें।"
            page = "Settings"
            return
        }

        if (!granted(Manifest.permission.RECORD_AUDIO)) {
            permissions.launch(
                arrayOf(Manifest.permission.RECORD_AUDIO)
            )
            return
        }

        runCatching {
            val f = File(
                dir,
                "SNS_${System.currentTimeMillis()}.m4a"
            )

            val r = if (Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }

            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()

            recorder = r
            recording = true
            paused = false
            note = "माइक्रोफ़ोन रिकॉर्डिंग शुरू हुई।"
        }.onFailure {
            note = "Recording शुरू नहीं हुई: ${it.message}"
        }
    }

    fun stopRecording() {
        runCatching {
            recorder?.stop()
        }.onFailure {
            note = "रिकॉर्डिंग सेव नहीं हो सकी।"
        }

        runCatching {
            recorder?.release()
        }

        recorder = null
        recording = false
        paused = false
        refreshFiles()
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { page = "Keypad" },
                containerColor = if (dark) Amber else Brown,
                contentColor = Color.White,
                shape = RoundedCornerShape(22.dp)
            ) {
                Text(
                    "⌗",
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                listOf(
                    "Home",
                    "Favourites",
                    "Contacts",
                    "Settings"
                ).forEach { p ->
                    NavigationBarItem(
                        selected = page == p,
                        onClick = {
                            page = p
                            if (p == "Home") refreshCalls()
                            if (p == "Contacts") refreshContacts()
                        },
                        icon = {
                            Text(
                                when (p) {
                                    "Home" -> "⌂"
                                    "Favourites" -> "☆"
                                    "Contacts" -> "♙"
                                    else -> "⚙"
                                }
                            )
                        },
                        label = { Text(p) }
                    )
                }
            }
        }
    ) { pad ->

        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
        ) {

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "☰",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .clickable { page = "Settings" }
                        .padding(end = 12.dp)
                )

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search contacts") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(28.dp)
                )

                Text(
                    "◎",
                    modifier = Modifier.padding(start = 10.dp),
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            when (page) {

                "Keypad" -> Column(
                    Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        dial.ifBlank { " " },
                        style = MaterialTheme.typography.headlineMedium
                    )

                    Row {
                        TextButton(
                            onClick = {
                                if (dial.isNotEmpty()) dial = dial.dropLast(1)
                            }
                        ) { Text("⌫") }

                        TextButton(
                            onClick = { dial = "" }
                        ) { Text("Clear") }
                    }

                    listOf("123", "456", "789", "*0#").forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.Center
                        ) {
                            row.forEach { ch ->
                                Surface(
                                    Modifier
                                        .padding(5.dp)
                                        .size(78.dp)
                                        .clickable { dial += ch },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 2.dp
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            ch.toString(),
                                            style = MaterialTheme.typography.headlineMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { makeCall(dial) },
                        modifier = Modifier
                            .fillMaxWidth(.78f)
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CallGreen
                        ),
                        shape = RoundedCornerShape(30.dp)
                    ) {
                        Text("☎  Call")
                    }

                    TextButton(
                        onClick = { saveNumber(dial) }
                    ) {
                        Text("Save number")
                    }
                }

                "Contacts" -> LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                ) {
                    items(
                        contacts.filter {
                            it.first.contains(search, true) ||
                                it.second.contains(search, true)
                        }
                    ) { c ->
                        ContactCard(
                            name = c.first,
                            number = c.second,
                            makeCall = { makeCall(c.second) },
                            sendMessage = { sendMessage(c.second) },
                            save = { saveNumber(c.second) }
                        )
                    }
                }

                "Settings" -> LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    item {
                        Text(
                            "Appearance",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            listOf("Light", "Dark", "System").forEach {
                                FilterChip(
                                    selected = theme == it,
                                    onClick = { onTheme(it) },
                                    label = { Text(it) }
                                )
                            }
                        }

                        HorizontalDivider()

                        // SIM preference settings
                        Text(
                            "SIM Preference",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 14.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            listOf(
                                "SIM1" to "SIM 1",
                                "SIM2" to "SIM 2",
                                "ASK" to "Always Ask"
                            ).forEach { (value, label) ->
                                FilterChip(
                                    selected = simPreference == value,
                                    onClick = {
                                        simPreference = value
                                        prefs.edit()
                                            .putString("sim_preference", value)
                                            .apply()
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text(
                            if (simAccounts.size >= 2) {
                                "दो SIM accounts उपलब्ध हैं।"
                            } else {
                                "फोन में अभी दो SIM accounts उपलब्ध नहीं दिख रहे।"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(top = 12.dp)
                        )

                        Text(
                            "Recording Settings",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 14.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Auto call recording option",
                                Modifier.weight(1f)
                            )
                            Switch(autoRec, { autoRec = it })
                        }

                        Text(
                            "यह विकल्प सेव होता है; Android/OEM अनुमति के बिना अपने-आप कॉल रिकॉर्ड नहीं करता।",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Recording consent accepted",
                                Modifier.weight(1f)
                            )
                            Switch(consent, { consent = it })
                        }

                        Text(
                            "रिकॉर्डिंग से पहले संबंधित लोगों की सहमति लें। माइक्रोफ़ोन रिकॉर्डिंग दोनों पक्षों की आवाज़ की गारंटी नहीं।",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Spacer(Modifier.height(10.dp))

                        if (!recording) {
                            Button(
                                onClick = { startRecording() }
                            ) {
                                Text("Start Manual Recording")
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= 24) {
                                            runCatching {
                                                if (paused) {
                                                    recorder?.resume()
                                                } else {
                                                    recorder?.pause()
                                                }
                                                paused = !paused
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (paused) "Resume" else "Pause")
                                }

                                Button(
                                    onClick = { stopRecording() }
                                ) {
                                    Text("Stop & Save")
                                }
                            }
                        }

                        Text(
                            "Saved recordings",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }

                    items(
                        files,
                        key = { it.absolutePath }
                    ) { f ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                f.name,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall
                            )

                            TextButton(
                                onClick = {
                                    if (playing == f.name) {
                                        runCatching {
                                            player?.stop()
                                            player?.release()
                                        }
                                        player = null
                                        playing = null
                                    } else {
                                        runCatching {
                                            player?.release()
                                            player = MediaPlayer().apply {
                                                setDataSource(f.absolutePath)
                                                prepare()
                                                start()
                                                setOnCompletionListener {
                                                    it.release()
                                                    player = null
                                                    playing = null
                                                }
                                            }
                                            playing = f.name
                                        }.onFailure {
                                            note = "Audio play नहीं हुआ।"
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    if (playing == f.name) "Stop" else "Play"
                                )
                            }

                            TextButton(
                                onClick = {
                                    f.delete()
                                    refreshFiles()
                                }
                            ) {
                                Text("Delete")
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            }
                        ) {
                            Text("App Permissions")
                        }

                        Text(
                            "Privacy: Contacts और Call Log फोन पर पढ़े जाते हैं। Recording ऐप के private storage में रहती है।",
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                "Favourites" -> Text(
                    "Favourites के लिए Contact detail/favourite save सुविधा अगली revision में जोड़नी होगी।",
                    Modifier.padding(20.dp)
                )

                else -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf(
                            "All",
                            "Missed",
                            "Incoming",
                            "Outgoing"
                        ).forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text(f) }
                            )
                        }
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Favourites",
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "View contacts",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                page = "Contacts"
                                refreshContacts()
                            }
                        )
                    }

                    val visible = calls.filter {
                        val okType = when (filter) {
                            "Missed" ->
                                it.type == CallLog.Calls.MISSED_TYPE

                            "Incoming" ->
                                it.type == CallLog.Calls.INCOMING_TYPE

                            "Outgoing" ->
                                it.type == CallLog.Calls.OUTGOING_TYPE

                            else -> true
                        }

                        okType &&
                            (
                                it.name.contains(search, true) ||
                                    it.number.contains(search, true)
                                )
                    }

                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp)
                    ) {
                        items(
                            visible,
                            key = { it.id }
                        ) { c ->
                            CallCard(
                                c,
                                dark,
                                { makeCall(c.number) },
                                { saveNumber(c.number) },
                                { deleteCall(c) }
                            )
                        }

                        item {
                            TextButton(
                                onClick = { confirmAll = true }
                            ) {
                                Text("Delete all call history")
                            }
                        }
                    }
                }
            }

            if (note.isNotBlank()) {
                Text(
                    note,
                    Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    // SIM selection dialog for Always Ask
    val numberForSimDialog = pendingSimNumber

    if (numberForSimDialog != null) {
        AlertDialog(
            onDismissRequest = {
                pendingSimNumber = null
            },
            title = {
                Text("Choose SIM")
            },
            text = {
                Text("किस SIM से कॉल करना चाहते हैं?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSimNumber = null
                        launchCall(
                            numberForSimDialog,
                            simAccounts.getOrNull(0)
                        )
                    }
                ) {
                    Text("SIM 1")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            pendingSimNumber = null
                            launchCall(
                                numberForSimDialog,
                                simAccounts.getOrNull(1)
                            )
                        }
                    ) {
                        Text("SIM 2")
                    }

                    TextButton(
                        onClick = {
                            pendingSimNumber = null
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = {
                confirmAll = false
            },
            title = {
                Text("Delete all call history?")
            },
            text = {
                Text("Android अनुमति दे तभी Call Log हटेगा।")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmAll = false
                        runCatching {
                            context.contentResolver.delete(
                                CallLog.Calls.CONTENT_URI,
                                null,
                                null
                            )
                            refreshCalls()
                        }.onFailure {
                            note = "Android ने Call Log delete करने से मना किया।"
                        }
                    }
                ) {
                    Text("Delete all")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        confirmAll = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

// Contact card with swipe gestures
@Composable
private fun ContactCard(
    name: String,
    number: String,
    makeCall: () -> Unit,
    sendMessage: () -> Unit,
    save: () -> Unit
) {
    var dragAmount by remember {
        mutableFloatStateOf(0f)
    }

    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .pointerInput(number) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragAmount > 65f) {
                            makeCall()
                        } else if (dragAmount < -65f) {
                            sendMessage()
                        }

                        dragAmount = 0f
                    },
                    onHorizontalDrag = { _, delta ->
                        dragAmount += delta
                    }
                )
            },
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f)
            ) {
                Text(
                    name,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    number,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            TextButton(
                onClick = makeCall
            ) {
                Text("Call")
            }

            TextButton(
                onClick = sendMessage
            ) {
                Text("Message")
            }

            TextButton(
                onClick = save
            ) {
                Text("Save")
            }
        }
    }
}
@Composable
private fun CallCard(
    row: SNSCallRow,
    dark: Boolean,
    call: () -> Unit,
    save: () -> Unit,
    delete: () -> Unit
) {
    var dragAmount by remember(row.id) {
        mutableFloatStateOf(0f)
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val revealWidth = with(density) { 105.dp.toPx() }
    val threshold = with(density) { 75.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF16A34A))
            .pointerInput(row.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragAmount >= threshold) {
                            call()
                        }
                        dragAmount = 0f
                    },
                    onDragCancel = {
                        dragAmount = 0f
                    },
                    onHorizontalDrag = { _, delta ->
                        dragAmount = (dragAmount + delta)
                            .coerceIn(0f, revealWidth)
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = "Call",
                tint = Color(0xFFB9F6CA),
                modifier = Modifier.size(28.dp)
            )

            Text(
                "  CALL",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = dragAmount
                },
            colors = CardDefaults.cardColors(
                containerColor = if (dark) {
                    Color(0xFF202020)
                } else {
                    Color.White
                }
            ),
            shape = RoundedCornerShape(20.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(
                            Color(0xFFE8F5E9),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        row.name.firstOrNull()?.uppercase() ?: "?",
                        color = Color(0xFF16833B),
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(row.name, fontWeight = FontWeight.Bold)

                    Text(
                        row.number,
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text(
                        "${callType(row.type)} • ${
                            DateFormat.getDateTimeInstance()
                                .format(Date(row.date))
                        }",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                IconButton(onClick = call) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Call",
                        tint = Color(0xFFB9F6CA),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}
private fun callType(type: Int) = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "Incoming"
    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
    CallLog.Calls.MISSED_TYPE -> "Missed"
    CallLog.Calls.REJECTED_TYPE -> "Rejected"
    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
    else -> "Call"
}
