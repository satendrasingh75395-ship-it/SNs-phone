package com.sns.phone

import android.app.role.RoleManager
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PREFS_NAME = "sns_phone_settings"
private const val THEME_KEY = "theme_mode"
private const val WALLPAPER_KEY = "keypad_wallpaper"

data class PhoneContact(
    val name: String,
    val number: String
)

data class RecentCall(
    val name: String,
    val number: String,
    val type: String,
    val date: String,
    val duration: String
)


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences(
            PREFS_NAME,
            MODE_PRIVATE
        )

        setContent {
            var themeMode by remember {
                mutableStateOf(
                    preferences.getString(THEME_KEY, "System") ?: "System"
                )
            }

            SNSPhoneApp(
                themeMode = themeMode,
                onThemeChange = { newTheme ->
                    themeMode = newTheme
                    preferences.edit()
                        .putString(THEME_KEY, newTheme)
                        .apply()
                },
                onCall = { number ->
                    val intent = Intent(
                        Intent.ACTION_DIAL,
                        Uri.parse("tel:${Uri.encode(number)}")
                    )
                    startActivity(intent)
                }
            )
        }

        // Default Phone App request
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val roleManager = getSystemService(RoleManager::class.java)

            if (
                roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
            ) {
                startActivityForResult(
                    roleManager.createRequestRoleIntent(
                        RoleManager.ROLE_DIALER
                    ),
                    1001
                )
            }
        }
    }
}


@Composable
fun SNSPhoneApp(
    themeMode: String,
    onThemeChange: (String) -> Unit,
    onCall: (String) -> Unit
) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()

    val darkMode = when (themeMode) {
        "Dark" -> true
        "Light" -> false
        else -> systemDark
    }

    val lightColors = lightColorScheme(
        primary = Color(0xFF00A843),
        onPrimary = Color.White,
        background = Color(0xFFF7F7F7),
        surface = Color.White,
        onSurface = Color(0xFF171717),
        secondaryContainer = Color(0xFFE5E5E5),
        onSecondaryContainer = Color(0xFF171717),
        outline = Color(0xFFBBBBBB)
    )

    val darkColors = darkColorScheme(
        primary = Color(0xFF00D65A),
        onPrimary = Color.Black,
        background = Color.Black,
        surface = Color(0xFF171717),
        onSurface = Color.White,
        secondaryContainer = Color(0xFF292929),
        onSecondaryContainer = Color.White,
        outline = Color(0xFF555555)
    )

    MaterialTheme(
        colorScheme = if (darkMode) darkColors else lightColors
    ) {
        PhoneMainScreen(
            themeMode = themeMode,
            onThemeChange = onThemeChange,
            onCall = onCall
        )
    }
}

@Composable
fun PhoneMainScreen(
    themeMode: String,
    onThemeChange: (String) -> Unit,
    onCall: (String) -> Unit
) {
    val context = LocalContext.current

    // FIX: Use 0 for MODE_PRIVATE.
    val preferences = remember {
        context.getSharedPreferences(PREFS_NAME, 0)
    }

    val colors = MaterialTheme.colorScheme

    var selectedTab by remember { mutableStateOf("Keypad") }
    var phoneNumber by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
   var recentFilter by remember { mutableStateOf("All") }
    var contacts by remember { mutableStateOf(listOf<PhoneContact>()) }
    var recentCalls by remember { mutableStateOf(listOf<RecentCall>()) }
    var permissionMessage by remember { mutableStateOf("") }

    var wallpaperUri by remember {
        mutableStateOf(
            preferences.getString(WALLPAPER_KEY, null)?.let {
                Uri.parse(it)
            }
        )
    }

    var wallpaperBitmap by remember(wallpaperUri) {
        mutableStateOf(
            wallpaperUri?.let { uri ->
                try {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)?.asImageBitmap()
                    }
                } catch (_: Exception) {
                    null
                }
            }
        )
    }

    val wallpaperPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )

                wallpaperUri = uri

                preferences.edit()
                    .putString(WALLPAPER_KEY, uri.toString())
                    .apply()

                permissionMessage = "Keypad wallpaper saved."
            } catch (_: Exception) {
                permissionMessage = "Photo save नहीं हो पाया। दोबारा कोशिश करें।"
            }
        }
    }

    fun loadContacts() {
        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val result = mutableListOf<PhoneContact>()

        try {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )

            cursor?.use {
                val nameIndex = it.getColumnIndex(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                )
                val numberIndex = it.getColumnIndex(
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )

                while (it.moveToNext()) {
                    val name = it.getString(nameIndex) ?: "Unknown"
                    val number = it.getString(numberIndex) ?: ""

                    if (number.isNotBlank()) {
                        result.add(PhoneContact(name, number))
                    }
                }
            }
        } catch (_: Exception) {
            permissionMessage = "Contacts पढ़ने में समस्या हुई।"
        }

        contacts = result
    }

    fun loadRecentCalls() {
        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALL_LOG
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        val result = mutableListOf<RecentCall>()

        try {
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
                ),
                null,
                null,
                CallLog.Calls.DATE + " DESC"
            )

            cursor?.use {
                while (it.moveToNext()) {
                    val name = it.getString(0) ?: "Unknown"
                    val number = it.getString(1) ?: ""
                    val callType = it.getInt(2)
                    val dateValue = it.getLong(3)
                    val durationValue = it.getLong(4)

                    val type = when (callType) {
                        CallLog.Calls.INCOMING_TYPE -> "Incoming"
                        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                        CallLog.Calls.MISSED_TYPE -> "Missed"
                        CallLog.Calls.REJECTED_TYPE -> "Rejected"
                        else -> "Other"
                    }

                    val date = SimpleDateFormat(
                        "dd MMM, hh:mm a",
                        Locale.getDefault()
                    ).format(Date(dateValue))

                    val duration =
                        "${durationValue / 60}m ${durationValue % 60}s"

                    result.add(
                        RecentCall(name, number, type, date, duration)
                    )
                }
            }
        } catch (_: Exception) {
            permissionMessage = "Call History पढ़ने में समस्या हुई।"
        }

        recentCalls = result
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            loadContacts()
            loadRecentCalls()
            permissionMessage = "Permission की जाँच पूरी हुई।"
        }

    fun requestPhonePermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG
            )
        )
    }

    LaunchedEffect(Unit) {
        loadContacts()
        loadRecentCalls()
    }

    val tabs = listOf(
        "Keypad",
        "Recent",
        "Contacts",
        "Recording",
        "Settings"
    )

    val icons = listOf(
        Icons.Filled.Call,
        Icons.Filled.History,
        Icons.Filled.People,
        Icons.Filled.Mic,
        Icons.Filled.Settings
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 15.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                tabs.forEachIndexed { index, tab ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                selectedTab = tab
                                searchText = ""

                                if (tab == "Contacts") loadContacts()
                                if (tab == "Recent") loadRecentCalls()
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = icons[index],
                            contentDescription = tab,
                            tint = if (selectedTab == tab)
                                colors.primary else colors.onSurface,
                            modifier = Modifier.size(26.dp)
                        )

                        Spacer(Modifier.height(5.dp))

                        Text(
                            tab,
                            color = if (selectedTab == tab)
                                colors.primary else colors.onSurface,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.outline)

            when (selectedTab) {

                "Keypad" -> {
                    Box(modifier = Modifier.fillMaxSize()) {

                        if (wallpaperBitmap != null) {
                            Image(
                                bitmap = wallpaperBitmap!!,
                                contentDescription = "Keypad wallpaper",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (wallpaperBitmap != null)
                                        Color.Black.copy(alpha = 0.42f)
                                    else Color.Transparent
                                )
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(20.dp))

                            Text(
                                "SNS Phone",
                                color = if (wallpaperBitmap != null)
                                    Color.White else colors.onSurface,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(20.dp))

                            BasicTextField(
                                value = phoneNumber,
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = if (wallpaperBitmap != null)
                                        Color.White else colors.primary,
                                    fontSize = 30.sp,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (phoneNumber.isEmpty()) {
                                            Text(
                                                "Enter number",
                                                color = if (wallpaperBitmap != null)
                                                    Color.White.copy(alpha = 0.75f)
                                                else colors.onSurface.copy(alpha = 0.5f),
                                                fontSize = 20.sp
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )

                            Spacer(Modifier.height(20.dp))

                            val keys = listOf(
                                listOf("1", "2", "3"),
                                listOf("4", "5", "6"),
                                listOf("7", "8", "9"),
                                listOf("*", "0", "#")
                            )

                            keys.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    row.forEach { key ->
                                        Button(
                                            onClick = { phoneNumber += key },
                                            modifier = Modifier
                                                .padding(vertical = 7.dp)
                                                .size(85.dp),
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor =
                                                    if (wallpaperBitmap != null)
                                                        Color.Black.copy(alpha = 0.55f)
                                                    else colors.secondaryContainer
                                            )
                                        ) {
                                            Text(
                                                key,
                                                color = if (wallpaperBitmap != null)
                                                    Color.White
                                                else colors.onSecondaryContainer,
                                                fontSize = 27.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Button(
                                    onClick = {
                                        if (phoneNumber.isNotBlank()) {
                                            onCall(phoneNumber)
                                        }
                                    },
                                    modifier = Modifier.size(75.dp),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF006B2B)
                                    )
                                ) {
                                    Icon(
                                        Icons.Filled.Call,
                                        contentDescription = "Call",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }

                                Spacer(Modifier.width(25.dp))

                                IconButton(
                                    onClick = {
                                        phoneNumber = phoneNumber.dropLast(1)
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Backspace,
                                        contentDescription = "Delete",
                                        tint = if (wallpaperBitmap != null)
                                            Color.White else colors.onSurface
                                    )
                                }
                            }

                            TextButton(onClick = { phoneNumber = "" }) {
                                Text(
                                    "Clear",
                                    color = if (wallpaperBitmap != null)
                                        Color.White else colors.onSurface
                                )
                            }

                            HorizontalDivider(
                                color = if (wallpaperBitmap != null)
                                    Color.White.copy(alpha = 0.4f)
                                else colors.outline,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )

                            TextButton(
                                onClick = {
                                    wallpaperPicker.launch(arrayOf("image/*"))
                                }
                            ) {
                                Icon(
                                    Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = if (wallpaperBitmap != null)
                                        Color.White else colors.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Change Keypad Photo",
                                    color = if (wallpaperBitmap != null)
                                        Color.White else colors.primary
                                )
                            }

                            if (wallpaperUri != null) {
                                TextButton(
                                    onClick = {
                                        wallpaperUri = null
                                        wallpaperBitmap = null
                                        preferences.edit()
                                            .remove(WALLPAPER_KEY)
                                            .apply()
                                        permissionMessage =
                                            "Default wallpaper restored."
                                    }
                                ) {
                                    Text(
                                        "Remove Photo",
                                        color = if (wallpaperBitmap != null)
                                            Color.White else colors.primary
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

                "Contacts" -> {
                    Column(Modifier.fillMaxSize()) {
                        Text(
                            "Contacts",
                            color = colors.onSurface,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )

                        OutlinedTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Search Contacts") },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = "Search")
                            },
                            singleLine = true
                        )

                        Button(
                            onClick = { requestPhonePermissions() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Text("Allow / Refresh Contacts")
                        }

                        if (contacts.isEmpty()) {
                            Text(
                                "Contacts नहीं मिले। Permission दें या फोन में Contacts सेव करें।",
                                color = colors.onSurface,
                                modifier = Modifier.padding(16.dp)
                            )
                        }

                        LazyColumn {
                            items(
                                contacts.filter {
                                    it.name.contains(searchText, true) ||
                                    it.number.contains(searchText, true)
                                }
                            ) { contact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            phoneNumber = contact.number
                                            selectedTab = "Keypad"
                                        }
                                        .padding(vertical = 12.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.AccountCircle,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(42.dp)
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 12.dp)
                                    ) {
                                        Text(
                                            contact.name,
                                            color = colors.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            contact.number,
                                            color = colors.onSurface.copy(alpha = 0.7f)
                                        )
                                    }

                                    IconButton(
                                        onClick = { onCall(contact.number) }
                                    ) {
                                        Icon(
                                            Icons.Filled.Call,
                                            contentDescription = "Call",
                                            tint = colors.primary
                                        )
                                    }
                                }

                                HorizontalDivider(color = colors.outline)
                            }
                        }
                    }
                }
           
"Recent" -> {
    Column(Modifier.fillMaxSize()) {

        Text(
            "Recent Calls",
            color = colors.onSurface,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(12.dp)
        )

        Button(
            onClick = {
                if (
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_CALL_LOG
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    loadRecentCalls()
                } else {
                    requestPhonePermissions()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Refresh Call History")
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("All", "Incoming", "Outgoing", "Missed", "Rejected")
                .forEach { filter ->
                    FilterChip(
                        selected = recentFilter == filter,
                        onClick = { recentFilter = filter },
                        label = { Text(filter) }
                    )
                }
        }

        val filteredCalls = recentCalls.filter {
            recentFilter == "All" || it.type == recentFilter
        }

        if (filteredCalls.isEmpty()) {
            Text(
                "इस श्रेणी में कोई कॉल नहीं मिली। Permission दें या Refresh करें।",
                color = colors.onSurface,
                modifier = Modifier.padding(16.dp)
            )
        }

        LazyColumn {
            items(filteredCalls) { call ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (call.type) {
                            "Missed" -> Icons.Filled.CallMissed
                            "Incoming" -> Icons.Filled.CallReceived
                            "Rejected" -> Icons.Filled.CallMissed
                            else -> Icons.Filled.CallMade
                        },
                        contentDescription = call.type,
                        tint = if (
                            call.type == "Missed" ||
                            call.type == "Rejected"
                        ) Color.Red else colors.primary
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    ) {
                        Text(
                            call.name,
                            color = colors.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(call.number, color = colors.onSurface)
                        Text(
                            "${call.type} • ${call.date} • ${call.duration}",
                            color = colors.onSurface.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                    }

                    IconButton(
                        onClick = { onCall(call.number) }
                    ) {
                        Icon(
                            Icons.Filled.Call,
                            contentDescription = "Call back",
                            tint = colors.primary
                        )
                    }
                }

                HorizontalDivider(color = colors.outline)
            }
        }
    }
}



                "Recording" -> PlaceholderPage(
                    "Call Recording",
                    "Recording सुविधा अभी जोड़ी नहीं गई है। Android और फोन निर्माता की अनुमति के अनुसार अलग सेवा जरूरी होगी।"
                )

                "Settings" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp)
                    ) {
                        Text(
                            "Settings",
                            color = colors.onSurface,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(25.dp))

                        Text(
                            "Appearance / Theme",
                            color = colors.primary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "Choose your preferred theme",
                            color = colors.onSurface
                        )

                        Spacer(Modifier.height(12.dp))

                        listOf("Light", "Dark", "System").forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onThemeChange(option) }
                                    .padding(vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = themeMode == option,
                                    onClick = { onThemeChange(option) }
                                )

                                Spacer(Modifier.width(12.dp))

                                Text(
                                    when (option) {
                                        "Light" -> "Light Mode"
                                        "Dark" -> "Dark Mode"
                                        else -> "System Default"
                                    },
                                    color = colors.onSurface,
                                    fontSize = 17.sp
                                )
                            }
                        }

                        HorizontalDivider(
                            color = colors.outline,
                            modifier = Modifier.padding(vertical = 15.dp)
                        )

                        Text(
                            "Permissions",
                            color = colors.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )

                        Button(
                            onClick = { requestPhonePermissions() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                        ) {
                            Text("Request Contacts and Call Log Permission")
                        }

                        Text(
                            permissionMessage,
                            color = colors.onSurface.copy(alpha = 0.7f)
                        )

                        Spacer(Modifier.height(20.dp))

                        Text(
                            "SNS Phone",
                            color = colors.onSurface,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "Version 1.0",
                            color = colors.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaceholderPage(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(15.dp))

        Text(
            message,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
    }
}
