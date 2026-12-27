
package com.sns.phone

import android.Manifest
import android.accounts.AccountManager
import android.app.role.RoleManager
import android.content.ContentProviderOperation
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
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.text.DateFormat
import java.util.Date

private val Cream = Color(0xFFFFF1E9)
private val Peach = Color(0xFFF4D7CC)
private val Brown = Color(0xFF7A3E25)
private val DarkBg = Color(0xFF171514)
private val DarkCard = Color(0xFF292321)
private val Amber = Color(0xFFD59A63)
private val CallGreen = Color(0xFF159B59)
private val MessageBlue = Color(0xFF1976D2)

data class SNSCallRow(
    val id: Long,
    val name: String,
    val number: String,
    val type: Int,
    val date: Long,
    val duration: Long
)

data class SNSContact(
    val id: Long,
    val name: String,
    val number: String
)

data class SNSSaveAccount(
    val label: String,
    val accountName: String?,
    val accountType: String?
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)

            val isDefaultDialer =
                rm != null &&
                rm.isRoleHeld(RoleManager.ROLE_DIALER)

            Toast.makeText(
                this,
                "SNS Default Dialer: $isDefaultDialer",
                Toast.LENGTH_LONG
            ).show()

            if (rm != null &&
                rm.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !isDefaultDialer
            ) {
                startActivityForResult(
                    rm.createRequestRoleIntent(
                        RoleManager.ROLE_DIALER
                    ),
                    501
                )
            }
        }

        setContent {
            SNSPhoneApp()
        }
    }
}

@Composable
private fun SNSPhoneApp() {
    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            "sns_phone",
            Context.MODE_PRIVATE
        )
    }

    var theme by remember {
        mutableStateOf(
            prefs.getString("theme", "Light") ?: "Light"
        )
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
            modifier = Modifier.fillMaxSize(),
            color = scheme.background
        ) {
            SNSHome(
                dark = dark,
                theme = theme,
                onTheme = {
                    theme = it
                    prefs.edit()
                        .putString("theme", it)
                        .apply()
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SNSHome(
    dark: Boolean,
    theme: String,
    onTheme: (String) -> Unit
) {
    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            "sns_phone",
            Context.MODE_PRIVATE
        )
    }

    var simPreference by remember {
        mutableStateOf(
            prefs.getString("sim_preference", "SIM1") ?: "SIM1"
        )
    }

    // Incoming Call Design: SNSInCallActivity के साथ वही preference key
    val incomingDesignPrefs = remember {
        context.getSharedPreferences(
            "sns_call_background",
            Context.MODE_PRIVATE
        )
    }

    var incomingAnswerStyle by remember {
        mutableIntStateOf(
            incomingDesignPrefs
                .getInt("incoming_answer_style", 1)
                .coerceIn(1, 4)
        )
    }

    var pendingSimNumber by remember {
        mutableStateOf<String?>(null)
    }

    val telecom = remember {
        context.getSystemService(
            Context.TELECOM_SERVICE
        ) as TelecomManager
    }

    val simAccounts = remember {
        runCatching {
            telecom.callCapablePhoneAccounts
        }.getOrDefault(emptyList())
    }

    var page by remember { mutableStateOf("Recents") }

    var search by remember {
        mutableStateOf(TextFieldValue(""))
    }

    var dial by remember {
        mutableStateOf(TextFieldValue(""))
    }

    var keypadVisible by remember { mutableStateOf(true) }

    var filter by remember { mutableStateOf("All") }
    var showFilter by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    var calls by remember {
        mutableStateOf(emptyList<SNSCallRow>())
    }

    var contacts by remember {
        mutableStateOf(emptyList<SNSContact>())
    }

    var selectedCall by remember {
        mutableStateOf<SNSCallRow?>(null)
    }

    var selectedContact by remember {
        mutableStateOf<SNSContact?>(null)
    }

    var showSaveDialog by remember { mutableStateOf(false) }
    var saveNumberDraft by remember { mutableStateOf("") }
    var saveNameDraft by remember { mutableStateOf("") }

    var note by remember { mutableStateOf("") }
    var tagText by remember { mutableStateOf("") }
    var showTagDialog by remember { mutableStateOf(false) }

    var consent by remember { mutableStateOf(false) }
    var autoRec by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }

    var recorder by remember {
        mutableStateOf<MediaRecorder?>(null)
    }

    var player by remember {
        mutableStateOf<MediaPlayer?>(null)
    }

    var playing by remember { mutableStateOf<String?>(null) }

    var files by remember {
        mutableStateOf(emptyList<File>())
    }

    var confirmAll by remember { mutableStateOf(false) }

    var callBackground by remember {
        mutableStateOf(
            prefs.getString("call_background", "Default") ?: "Default"
        )
    }

    var customBackground by remember {
        mutableStateOf(
            prefs.getString("custom_call_background", "") ?: ""
        )
    }

    val dir = remember {
        File(
            context.getExternalFilesDir(null),
            "SNSRecordings"
        ).apply {
            mkdirs()
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            customBackground = uri.toString()
            callBackground = "Custom"

            prefs.edit()
                .putString(
                    "custom_call_background",
                    customBackground
                )
                .putString("call_background", "Custom")
                .apply()

            note = "Custom call background चुना गया।"
        }
    }

    fun granted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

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
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        out.add(
                            SNSCallRow(
                                cursor.getLong(0),
                                cursor.getString(2)
                                    ?: cursor.getString(1)
                                    ?: "Unknown",
                                cursor.getString(1) ?: "",
                                cursor.getInt(3),
                                cursor.getLong(4),
                                cursor.getLong(5)
                            )
                        )
                    }
                }
            }
        }

        calls = out
    }

    fun refreshContacts() {
        val out = mutableListOf<SNSContact>()

        if (granted(Manifest.permission.READ_CONTACTS)) {
            runCatching {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        out.add(
                            SNSContact(
                                cursor.getLong(0),
                                cursor.getString(1) ?: "",
                                cursor.getString(2) ?: ""
                            )
                        )
                    }
                }
            }
        }

        contacts = out
    }

    val permissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshCalls()
        refreshContacts()
    }

    LaunchedEffect(Unit) {
        permissions.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.WRITE_CONTACTS,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.WRITE_CALL_LOG,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.RECORD_AUDIO
            )
        )

        refreshCalls()
        refreshContacts()
        refreshFiles()
    }

    fun launchCall(
        number: String,
        account: PhoneAccountHandle? = null
    ) {
        if (number.isBlank()) return

        if (!granted(Manifest.permission.CALL_PHONE)) {
            runCatching {
                context.startActivity(
                    Intent(
                        Intent.ACTION_DIAL,
                        Uri.parse("tel:${Uri.encode(number)}")
                    )
                )
            }
            return
        }

        runCatching {
            val extras = Bundle()

            if (account != null) {
                extras.putParcelable(
                    TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,
                    account
                )
            }

            telecom.placeCall(
                Uri.fromParts("tel", number, null),
                extras
            )
        }.onFailure {
            note = "Call शुरू नहीं हुई: ${it.message}"
        }
    }

    fun makeCall(number: String) {
        if (number.isBlank()) return

        if (simAccounts.size < 2) {
            launchCall(number, simAccounts.firstOrNull())
            return
        }

        when (simPreference) {
            "SIM1" -> launchCall(number, simAccounts[0])
            "SIM2" -> launchCall(number, simAccounts[1])
            else -> pendingSimNumber = number
        }
    }

    fun makeVideoCall(number: String) {
        if (number.isBlank()) return

        runCatching {
            val intent = Intent(
                Intent.ACTION_CALL,
                Uri.parse("tel:${Uri.encode(number)}")
            ).apply {
                putExtra(
                    TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE,
                    VideoProfile.STATE_BIDIRECTIONAL
                )
            }

            context.startActivity(intent)
        }.onFailure {
            note = "Video Call उपलब्ध नहीं है या फोन ने अनुमति नहीं दी।"
        }
    }

    fun sendMessage(number: String) {
        if (number.isBlank()) return

        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_SENDTO,
                    Uri.parse("smsto:${Uri.encode(number)}")
                )
            )
        }.onFailure {
            note = "SMS ऐप नहीं खुला।"
        }
    }

    fun saveNumber(number: String) {
        saveNumberDraft = number
        saveNameDraft = ""
        showSaveDialog = true
    }

    fun addNewContact() {
        saveNumberDraft = ""
        saveNameDraft = ""
        showSaveDialog = true
    }

    fun saveContactToAccount(
        name: String,
        number: String,
        target: SNSSaveAccount
    ) {
        if (number.isBlank()) {
            note = "कृपया फ़ोन नंबर लिखें।"
            return
        }
        if (!granted(Manifest.permission.WRITE_CONTACTS)) {
            note = "Contacts लिखने की अनुमति नहीं है।"
            return
        }
        runCatching {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, target.accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, target.accountName)
                    .build()
            )
            if (name.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(
                            ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                            name.trim()
                        )
                        .build()
                )
            }
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number.trim())
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            refreshContacts()
            note = "Contact सेव हो गया (${target.label})।"
        }.onFailure {
            // Fallback to system editor if direct account insert is blocked by device/SIM
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_INSERT).apply {
                        type = ContactsContract.RawContacts.CONTENT_TYPE
                        putExtra(ContactsContract.Intents.Insert.PHONE, number.trim())
                        if (name.isNotBlank()) {
                            putExtra(ContactsContract.Intents.Insert.NAME, name.trim())
                        }
                    }
                )
            }
            note = "सीधे सेव नहीं हुआ, इसलिए Contacts एडिटर खोला गया।"
        }
    }

    fun editContact(contact: SNSContact) {
        runCatching {
            val uri = ContentUris.withAppendedId(
                ContactsContract.Contacts.CONTENT_URI,
                contact.id
            )

            context.startActivity(
                Intent(Intent.ACTION_EDIT).apply {
                    setDataAndType(
                        uri,
                        ContactsContract.Contacts.CONTENT_ITEM_TYPE
                    )
                }
            )
        }.onFailure {
            note = "Contact Edit नहीं खुला।"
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
            note = "Call Log delete अनुरोध भेजा गया।"
        }.onFailure {
            note = "Android ने Call Log delete करने की अनुमति नहीं दी।"
        }
    }

    fun deleteNumberHistory(number: String) {
        val matchingRows = calls.filter {
            samePhoneNumber(it.number, number)
        }

        runCatching {
            var deleted = 0

            matchingRows.forEach { row ->
                deleted += context.contentResolver.delete(
                    ContentUris.withAppendedId(
                        CallLog.Calls.CONTENT_URI,
                        row.id
                    ),
                    null,
                    null
                )
            }

            refreshCalls()
            note = "$deleted कॉल रिकॉर्ड हटाने का अनुरोध भेजा गया।"
        }.onFailure {
            note = "Android ने History हटाने की अनुमति नहीं दी।"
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
            val file = File(
                dir,
                "SNS_${System.currentTimeMillis()}.m4a"
            )

            val mediaRecorder = if (Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }

            mediaRecorder.setAudioSource(
                MediaRecorder.AudioSource.MIC
            )

            mediaRecorder.setOutputFormat(
                MediaRecorder.OutputFormat.MPEG_4
            )

            mediaRecorder.setAudioEncoder(
                MediaRecorder.AudioEncoder.AAC
            )

            mediaRecorder.setOutputFile(file.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()

            recorder = mediaRecorder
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
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                listOf(
                    "Keypad",
                    "Recents",
                    "Contacts"
                ).forEach { tab ->
                    NavigationBarItem(
                        selected = page == tab,
                        onClick = {
                            page = tab
                            if (tab == "Keypad") keypadVisible = true
                            if (tab == "Recents") refreshCalls()
                            if (tab == "Contacts") refreshContacts()
                        },
                        icon = {
                            Text(
                                when (tab) {
                                    "Keypad" -> "⌗"
                                    "Recents" -> "◷"
                                    else -> "♙"
                                }
                            )
                        },
                        label = {
                            Text(tab)
                        }
                    )
                }
            }
        }
    ) { paddingValues ->

        Column(
            Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 14.dp,
                        vertical = 10.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {

                OutlinedTextField(
                    value = search,
                    onValueChange = {
                        search = it
                    },
                    placeholder = {
                        Text("Search contacts or numbers")
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(26.dp)
                )

                TextButton(
                    onClick = {
                        showFilter = !showFilter
                    }
                ) {
                    Text(
                        "☷",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                Box {
                    TextButton(
                        onClick = {
                            menuOpen = true
                        }
                    ) {
                        Text(
                            "⋮",
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = {
                            menuOpen = false
                        }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            onClick = {
                                menuOpen = false
                                page = "Settings"
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Refresh call history") },
                            onClick = {
                                menuOpen = false
                                refreshCalls()
                                refreshContacts()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Delete all call history") },
                            onClick = {
                                menuOpen = false
                                confirmAll = true
                            }
                        )
                    }
                }
            }

            if (showFilter && page == "Recents") {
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
                        "Outgoing",
                        "Rejected"
                    ).forEach { item ->
                        FilterChip(
                            selected = filter == item,
                            onClick = { filter = item },
                            label = { Text(item) }
                        )
                    }
                }
            }

            when (page) {

                "Keypad" -> {
                    val typedDigits = dial.text.filter { it.isDigit() }
                    val matchingContacts = remember(dial.text, contacts) {
                        if (dial.text.isBlank()) {
                            emptyList()
                        } else {
                            contacts.filter { contact ->
                                val contactDigits = contact.number.filter { it.isDigit() }
                                val numberMatches =
                                    typedDigits.length >= 2 &&
                                    contactDigits.contains(typedDigits)
                                val nameMatches =
                                    contact.name.contains(dial.text.trim(), ignoreCase = true)
                                numberMatches || nameMatches
                            }.distinctBy { it.id to it.number }
                        }
                    }

                    val listState = rememberLazyListState()

                    // Hide keypad automatically when user scrolls search list upward
                    LaunchedEffect(listState.isScrollInProgress, listState.firstVisibleItemIndex) {
                        if (listState.isScrollInProgress && matchingContacts.isNotEmpty() && listState.firstVisibleItemIndex > 0) {
                            keypadVisible = false
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        // Layer 1 (BEHIND Keypad): Search Results List with Swipe-to-Call & Swipe-to-Message
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(
                                top = 6.dp,
                                bottom = if (keypadVisible) 420.dp else 90.dp
                            )
                        ) {
                            items(
                                matchingContacts,
                                key = { "${it.id}_${it.number}" }
                            ) { contact ->
                                SwipeableContactRow(
                                    name = contact.name,
                                    number = contact.number,
                                    dark = dark,
                                    onClick = {
                                        dial = TextFieldValue(
                                            contact.number,
                                            TextRange(contact.number.length)
                                        )
                                    },
                                    onCall = { makeCall(contact.number) },
                                    onMessage = { sendMessage(contact.number) }
                                )
                            }
                        }

                        // Layer 2 (IN FRONT, anchored at bottom): Fixed Keypad that hides smoothly on scroll
                        androidx.compose.animation.AnimatedVisibility(
                            visible = keypadVisible,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                tonalElevation = 6.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    OutlinedTextField(
                                        value = dial,
                                        onValueChange = { dial = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("Enter phone number") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone
                                        ),
                                        textStyle = MaterialTheme.typography.headlineMedium
                                    )

                                    Spacer(Modifier.height(6.dp))

                                    listOf("123", "456", "789").forEach { row ->
                                        Row(horizontalArrangement = Arrangement.Center) {
                                            row.forEach { character ->
                                                Surface(
                                                    modifier = Modifier
                                                        .padding(6.dp)
                                                        .size(70.dp)
                                                        .clickable {
                                                            dial = insertAtCursor(dial, character.toString())
                                                        },
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surface,
                                                    tonalElevation = 2.dp
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            character.toString(),
                                                            style = MaterialTheme.typography.headlineMedium
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.Center) {
                                        listOf('*', '0', '#').forEach { character ->
                                            Surface(
                                                modifier = Modifier
                                                    .padding(6.dp)
                                                    .size(70.dp)
                                                    .combinedClickable(
                                                        onClick = {
                                                            dial = insertAtCursor(dial, character.toString())
                                                        },
                                                        onLongClick = {
                                                            if (character == '0') {
                                                                dial = insertAtCursor(dial, "+")
                                                            }
                                                        }
                                                    ),
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surface,
                                                tonalElevation = 2.dp
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        character.toString(),
                                                        style = MaterialTheme.typography.headlineMedium
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = { dial = TextFieldValue("") }) {
                                            Text("Clear")
                                        }

                                        Button(
                                            onClick = { makeCall(dial.text) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(52.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = CallGreen
                                            ),
                                            shape = RoundedCornerShape(30.dp)
                                        ) {
                                            Text("☎ Call")
                                        }

                                        TextButton(onClick = { dial = deleteAtCursor(dial) }) {
                                            Text("⌫")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        TextButton(onClick = { saveNumber(dial.text) }) {
                                            Text("Save number")
                                        }
                                        TextButton(onClick = { keypadVisible = false }) {
                                            Text("Hide keypad")
                                        }
                                    }
                                }
                            }
                        }

                        // Floating button to restore keypad when hidden by scroll
                        if (!keypadVisible) {
                            FloatingActionButton(
                                onClick = { keypadVisible = true },
                                containerColor = CallGreen,
                                contentColor = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(16.dp)
                            ) {
                                Icon(Icons.Default.Dialpad, contentDescription = "Show keypad")
                            }
                        }
                    }
                }

                "Contacts" -> Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Contacts",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Button(onClick = { addNewContact() }) {
                            Text("+ Add Contact")
                        }
                    }

                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp)
                    ) {
                        items(
                            contacts.filter {
                                it.name.contains(search.text, true) ||
                                    it.number.contains(search.text, true)
                            },
                            key = { "${it.id}_${it.number}" }
                        ) { contact ->
                            SwipeableContactRow(
                                name = contact.name,
                                number = contact.number,
                                dark = dark,
                                onClick = {
                                    selectedContact = contact
                                    refreshCalls()
                                },
                                onCall = { makeCall(contact.number) },
                                onMessage = { sendMessage(contact.number) }
                            )
                        }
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
                            listOf("Light", "Dark", "System").forEach { item ->
                                FilterChip(
                                    selected = theme == item,
                                    onClick = { onTheme(item) },
                                    label = { Text(item) }
                                )
                            }
                        }

                        HorizontalDivider()

                        Text(
                            "Incoming Call Design",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 14.dp)
                        )

                        Text(
                            "कॉल आने पर नीचे चुना हुआ डिज़ाइन ही दिखाई देगा।",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = incomingAnswerStyle == 1,
                                    onClick = {
                                        incomingAnswerStyle = 1
                                        incomingDesignPrefs.edit()
                                            .putInt("incoming_answer_style", 1)
                                            .apply()
                                    },
                                    label = { Text("1. Side Swipe") }
                                )

                                FilterChip(
                                    selected = incomingAnswerStyle == 2,
                                    onClick = {
                                        incomingAnswerStyle = 2
                                        incomingDesignPrefs.edit()
                                            .putInt("incoming_answer_style", 2)
                                            .apply()
                                    },
                                    label = { Text("2. Vertical Swipe") }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = incomingAnswerStyle == 3,
                                    onClick = {
                                        incomingAnswerStyle = 3
                                        incomingDesignPrefs.edit()
                                            .putInt("incoming_answer_style", 3)
                                            .apply()
                                    },
                                    label = { Text("3. Center Swipe") }
                                )

                                FilterChip(
                                    selected = incomingAnswerStyle == 4,
                                    onClick = {
                                        incomingAnswerStyle = 4
                                        incomingDesignPrefs.edit()
                                            .putInt("incoming_answer_style", 4)
                                            .apply()
                                    },
                                    label = { Text("4. Answer / Reject") }
                                )
                            }
                        }

                        HorizontalDivider()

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

                        HorizontalDivider(modifier = Modifier.padding(top = 12.dp))

                        Text(
                            "Call Background",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 14.dp)
                        )

                        Text(
                            "कॉल स्क्रीन के लिए बैकग्राउंड चुनें।",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Column(
                            Modifier.padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "Black" to Color.Black,
                                "Default" to Color(0xFF202124),
                                "Blue" to Color(0xFF123B67),
                                "Green" to Color(0xFF145A40),
                                "Purple" to Color(0xFF45275F)
                            ).forEach { (name, color) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(color)
                                        .clickable {
                                            callBackground = name
                                            prefs.edit()
                                                .putString("call_background", name)
                                                .apply()
                                        }
                                        .padding(13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(name, color = Color.White, modifier = Modifier.weight(1f))
                                    if (callBackground == name) Text("✓", color = Color.White)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { photoPicker.launch("image/*") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Choose photo from phone")
                        }

                        HorizontalDivider(modifier = Modifier.padding(top = 12.dp))

                        Text(
                            "Recording Settings",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 14.dp)
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto call recording option", Modifier.weight(1f))
                            Switch(checked = autoRec, onCheckedChange = { autoRec = it })
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Recording consent accepted", Modifier.weight(1f))
                            Switch(checked = consent, onCheckedChange = { consent = it })
                        }

                        Spacer(Modifier.height(10.dp))

                        if (!recording) {
                            Button(onClick = { startRecording() }) {
                                Text("Start Manual Recording")
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= 24) {
                                            runCatching {
                                                if (paused) recorder?.resume() else recorder?.pause()
                                                paused = !paused
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (paused) "Resume" else "Pause")
                                }
                                Button(onClick = { stopRecording() }) {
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

                    items(files, key = { it.absolutePath }) { file ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(file.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(
                                onClick = {
                                    if (playing == file.name) {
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
                                                setDataSource(file.absolutePath)
                                                prepare()
                                                start()
                                                setOnCompletionListener {
                                                    it.release()
                                                    player = null
                                                    playing = null
                                                }
                                            }
                                            playing = file.name
                                        }.onFailure { note = "Audio play नहीं हुआ।" }
                                    }
                                }
                            ) {
                                Text(if (playing == file.name) "Stop" else "Play")
                            }
                            TextButton(onClick = { file.delete(); refreshFiles() }) {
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
                    }
                }

                else -> {
                    val visible = calls.filter { call ->
                        val okType = when (filter) {
                            "Missed" -> call.type == CallLog.Calls.MISSED_TYPE
                            "Incoming" -> call.type == CallLog.Calls.INCOMING_TYPE
                            "Outgoing" -> call.type == CallLog.Calls.OUTGOING_TYPE
                            "Rejected" -> call.type == CallLog.Calls.REJECTED_TYPE
                            else -> true
                        }
                        okType && (
                            call.name.contains(search.text, true) ||
                                call.number.contains(search.text, true)
                            )
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Recent Calls", fontWeight = FontWeight.Bold)
                        Text(
                            "Contacts",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                page = "Contacts"
                                refreshContacts()
                            }
                        )
                    }

                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp)
                    ) {
                        items(visible, key = { it.id }) { call ->
                            CallCard(
                                row = call,
                                dark = dark,
                                call = { makeCall(call.number) },
                                message = { sendMessage(call.number) },
                                details = {
                                    selectedCall = call
                                    refreshCalls()
                                }
                            )
                        }

                        item {
                            if (visible.isEmpty()) {
                                Text("कोई Call History नहीं मिली।", Modifier.padding(20.dp))
                            }
                            TextButton(onClick = { confirmAll = true }) {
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

    // Save Contact Dialog (Phone / SIM / Specific Email ID)
    if (showSaveDialog) {
        val availableAccounts = remember {
            val list = mutableListOf(
                SNSSaveAccount("Phone (Device)", null, null),
                SNSSaveAccount("SIM Card", "SIM", "com.android.sim")
            )
            runCatching {
                val am = AccountManager.get(context)
                am.getAccountsByType("com.google").forEach { acc ->
                    list.add(SNSSaveAccount("Email: ${acc.name}", acc.name, acc.type))
                }
            }
            list
        }
        var selectedAccount by remember { mutableStateOf(availableAccounts.first()) }

        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = saveNameDraft,
                        onValueChange = { saveNameDraft = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = saveNumberDraft,
                        onValueChange = { saveNumberDraft = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("कहाँ सेव करना है? चुनें:", fontWeight = FontWeight.Bold)
                    availableAccounts.forEach { acc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedAccount = acc }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedAccount == acc,
                                onClick = { selectedAccount = acc }
                            )
                            Text(acc.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        saveContactToAccount(saveNameDraft, saveNumberDraft, selectedAccount)
                        showSaveDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    val numberForSimDialog = pendingSimNumber
    if (numberForSimDialog != null) {
        AlertDialog(
            onDismissRequest = { pendingSimNumber = null },
            title = { Text("Choose SIM") },
            text = { Text("किस SIM से कॉल करना चाहते हैं?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSimNumber = null
                        launchCall(numberForSimDialog, simAccounts.getOrNull(0))
                    }
                ) { Text("SIM 1") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            pendingSimNumber = null
                            launchCall(numberForSimDialog, simAccounts.getOrNull(1))
                        }
                    ) { Text("SIM 2") }
                    TextButton(onClick = { pendingSimNumber = null }) { Text("Cancel") }
                }
            }
        )
    }

    selectedContact?.let { contact ->
        val history = calls.filter { samePhoneNumber(it.number, contact.number) }
        AlertDialog(
            onDismissRequest = { selectedContact = null },
            title = { Text(contact.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(contact.number)
                    HorizontalDivider()
                    Text("इस नंबर की Call History", fontWeight = FontWeight.Bold)
                    if (history.isEmpty()) {
                        Text("इस नंबर की कोई Call History नहीं मिली।")
                    } else {
                        history.forEach { call ->
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Text(callType(call.type))
                                Text(
                                    DateFormat.getDateTimeInstance().format(Date(call.date)),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text("Duration: ${call.duration} seconds", style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val number = contact.number
                                selectedContact = null
                                makeCall(number)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Call") }
                        OutlinedButton(
                            onClick = {
                                val number = contact.number
                                selectedContact = null
                                sendMessage(number)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Message") }
                    }
                    OutlinedButton(
                        onClick = {
                            editContact(contact)
                            selectedContact = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Edit Contact") }
                    TextButton(
                        onClick = { selectedContact = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Close") }
                }
            }
        )
    }

    selectedCall?.let { row ->
        val numberHistory = calls.filter { samePhoneNumber(it.number, row.number) }
        AlertDialog(
            onDismissRequest = { selectedCall = null },
            title = { Text(row.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row.number)
                    Text("Type: ${callType(row.type)}")
                    Text("Date: ${DateFormat.getDateTimeInstance().format(Date(row.date))}")
                    Text("Duration: ${row.duration} seconds")
                    HorizontalDivider()
                    Text("इस नंबर की पूरी Call History", fontWeight = FontWeight.Bold)
                    if (numberHistory.isEmpty()) {
                        Text("कोई History नहीं मिली।")
                    } else {
                        numberHistory.forEach { item ->
                            Column(Modifier.padding(vertical = 3.dp)) {
                                Text(callType(item.type))
                                Text(
                                    DateFormat.getDateTimeInstance().format(Date(item.date)),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text("Duration: ${item.duration} seconds", style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                val number = row.number
                                selectedCall = null
                                makeCall(number)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Call") }
                        OutlinedButton(
                            onClick = {
                                val number = row.number
                                selectedCall = null
                                sendMessage(number)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("SMS") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val number = row.number
                                selectedCall = null
                                makeVideoCall(number)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Video Call") }
                        OutlinedButton(
                            onClick = {
                                val number = row.number
                                selectedCall = null
                                saveNumber(number)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Add Contact") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                selectedCall = null
                                showTagDialog = true
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Add Tag") }
                        OutlinedButton(
                            onClick = {
                                note = "Number block करने के लिए फोन की Blocked Numbers सुविधा इस्तेमाल करें।"
                                selectedCall = null
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Block") }
                    }
                    TextButton(
                        onClick = {
                            val selected = row
                            selectedCall = null
                            deleteCall(selected)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Delete this call record") }
                    TextButton(
                        onClick = {
                            deleteNumberHistory(row.number)
                            selectedCall = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Delete this number's history") }
                    TextButton(
                        onClick = { selectedCall = null },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Close") }
                }
            }
        )
    }

    if (showTagDialog) {
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("Add Tag") },
            text = {
                OutlinedTextField(
                    value = tagText,
                    onValueChange = { tagText = it },
                    label = { Text("Tag") },
                    placeholder = { Text("Enter tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        note = if (tagText.isBlank()) "Tag खाली है।"
                        else "Tag '$tagText' दर्ज हुआ।"
                        tagText = ""
                        showTagDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTagDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Delete all call history?") },
            text = { Text("Android अनुमति दे तभी Call Log हटेगा।") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmAll = false
                        runCatching {
                            context.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null)
                            refreshCalls()
                        }.onFailure { note = "Android ने Call Log delete करने से मना किया।" }
                    }
                ) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAll = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SwipeableContactRow(
    name: String,
    number: String,
    dark: Boolean,
    onClick: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit
) {
    var dragAmount by remember(number) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val revealWidth = with(density) { 105.dp.toPx() }
    val threshold = with(density) { 70.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                when {
                    dragAmount > 0f -> Color(0xFF16A34A)
                    dragAmount < 0f -> MessageBlue
                    else -> Color.Transparent
                }
            )
            .pointerInput(number) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragAmount >= threshold -> onCall()
                            dragAmount <= -threshold -> onMessage()
                        }
                        dragAmount = 0f
                    },
                    onDragCancel = { dragAmount = 0f },
                    onHorizontalDrag = { _, delta ->
                        dragAmount = (dragAmount + delta).coerceIn(-revealWidth, revealWidth)
                    }
                )
            }
    ) {
        if (dragAmount > 0f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Call, "Call", tint = Color.White, modifier = Modifier.size(24.dp))
                Text("  CALL", color = Color.White, fontWeight = FontWeight.Bold)
            }
        } else if (dragAmount < 0f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SMS  ", color = Color.White, fontWeight = FontWeight.Bold)
                Icon(Icons.Default.Message, "SMS", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragAmount }
                .clickable { onClick() },
            colors = CardDefaults.cardColors(
                containerColor = if (dark) Color(0xFF202020) else Color.White
            ),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(Peach, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        name.firstOrNull()?.uppercase() ?: "?",
                        color = Brown,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(name, fontWeight = FontWeight.Bold)
                    Text(number, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CallCard(
    row: SNSCallRow,
    dark: Boolean,
    call: () -> Unit,
    message: () -> Unit,
    details: () -> Unit
) {
    var dragAmount by remember(row.id) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val revealWidth = with(density) { 105.dp.toPx() }
    val threshold = with(density) { 75.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .heightIn(min = 88.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                when {
                    dragAmount > 0f -> Color(0xFF16A34A)
                    dragAmount < 0f -> MessageBlue
                    else -> Color.Transparent
                }
            )
            .pointerInput(row.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragAmount >= threshold -> call()
                            dragAmount <= -threshold -> message()
                        }
                        dragAmount = 0f
                    },
                    onDragCancel = { dragAmount = 0f },
                    onHorizontalDrag = { _, delta ->
                        dragAmount = (dragAmount + delta).coerceIn(-revealWidth, revealWidth)
                    }
                )
            }
    ) {
        if (dragAmount > 0f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Call, "Call", tint = Color(0xFFB9F6CA), modifier = Modifier.size(28.dp))
                Text("  CALL", color = Color.White, fontWeight = FontWeight.Bold)
            }
        } else if (dragAmount < 0f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SMS  ", color = Color.White, fontWeight = FontWeight.Bold)
                Icon(Icons.Default.Message, "SMS", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = dragAmount }
                .clickable { details() },
            colors = CardDefaults.cardColors(
                containerColor = if (dark) Color(0xFF202020) else Color.White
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
                        .background(Color(0xFFE8F5E9), CircleShape),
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
                    Text(row.number, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${callType(row.type)} • ${DateFormat.getDateTimeInstance().format(Date(row.date))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                IconButton(
                    onClick = details,
                    modifier = Modifier
                        .size(42.dp)
                        .background(if (dark) Color(0xFF3A3A3A) else Cream, CircleShape)
                ) {
                    Text("i", color = if (dark) Color.White else Brown, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun insertAtCursor(field: TextFieldValue, value: String): TextFieldValue {
    val start = minOf(field.selection.start, field.selection.end).coerceIn(0, field.text.length)
    val end = maxOf(field.selection.start, field.selection.end).coerceIn(0, field.text.length)
    val updated = field.text.replaceRange(start, end, value)
    return TextFieldValue(text = updated, selection = TextRange(start + value.length))
}

private fun deleteAtCursor(field: TextFieldValue): TextFieldValue {
    val start = minOf(field.selection.start, field.selection.end).coerceIn(0, field.text.length)
    val end = maxOf(field.selection.start, field.selection.end).coerceIn(0, field.text.length)
    return when {
        start != end -> TextFieldValue(text = field.text.removeRange(start, end), selection = TextRange(start))
        start > 0 -> TextFieldValue(text = field.text.removeRange(start - 1, start), selection = TextRange(start - 1))
        else -> field
    }
}

private fun samePhoneNumber(first: String, second: String): Boolean {
    val a = first.filter { it.isDigit() }
    val b = second.filter { it.isDigit() }
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    return a.length >= 10 && b.length >= 10 && a.takeLast(10) == b.takeLast(10)
}

private fun callType(type: Int): String {
    return when (type) {
        CallLog.Calls.INCOMING_TYPE -> "Incoming"
        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
        CallLog.Calls.MISSED_TYPE -> "Missed"
        CallLog.Calls.REJECTED_TYPE -> "Rejected"
        CallLog.Calls.BLOCKED_TYPE -> "Blocked"
        else -> "Call"
    }
}
