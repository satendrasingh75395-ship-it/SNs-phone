package com.sns.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

data class CallLogEntry(
    val id: String,
    val number: String,
    val name: String,
    val type: Int,
    val date: Long,
    val duration: Long
)

data class ContactEntry(
    val id: String,
    val name: String,
    val number: String,
    val photoUri: String? = null
)

data class OneUiColors(
    val bgPrimary: Color,
    val cardBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val accentGreen: Color,
    val accentBlue: Color,
    val dangerRed: Color,
    val navBg: Color
)

@Composable
fun rememberOneUiColors(themeMode: Int): OneUiColors {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    return if (isDark) {
        OneUiColors(
            bgPrimary = Color(0xFF000000),
            cardBg = Color(0xFF1A1A1A),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF9E9E9E),
            divider = Color(0xFF2C2C2C),
            accentGreen = Color(0xFF1CB85C),
            accentBlue = Color(0xFF0072DE),
            dangerRed = Color(0xFFEF5350),
            navBg = Color(0xFF0A0A0A)
        )
    } else {
        OneUiColors(
            bgPrimary = Color(0xFFF2F2F2),
            cardBg = Color(0xFFFFFFFF),
            textPrimary = Color(0xFF121212),
            textSecondary = Color(0xFF707070),
            divider = Color(0xFFEDEDED),
            accentGreen = Color(0xFF1CB85C),
            accentBlue = Color(0xFF0072DE),
            dangerRed = Color(0xFFE53935),
            navBg = Color(0xFFFFFFFF)
        )
    }
}

class MainActivity : ComponentActivity() {

    private val requestPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            promptDefaultDialer()
        }

    fun openAddContact(number: String) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, number)
        }
        startActivity(intent)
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
            OneUiDialerRoot()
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
fun OneUiDialerRoot() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sns_theme_prefs", Context.MODE_PRIVATE) }
    var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", 0)) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val colors = rememberOneUiColors(themeMode)

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Keypad, 1=Recents, 2=Contacts
    var dialedNumber by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var filterMissedOnly by remember { mutableStateOf(false) }

    var callLogs by remember { mutableStateOf(loadCallLogs(context)) }
    var contacts by remember { mutableStateOf(loadContacts(context)) }
    var expandedId by remember { mutableStateOf<String?>(null) }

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
        containerColor = colors.bgPrimary,
        bottomBar = {
            NavigationBar(containerColor = colors.navBg, tonalElevation = 0.dp) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dialpad, contentDescription = null) },
                    label = { Text("Keypad", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.accentGreen,
                        selectedTextColor = colors.accentGreen,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        callLogs = loadCallLogs(context)
                    },
                    icon = { Icon(Icons.Default.Call, contentDescription = null) },
                    label = { Text("Recents", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.accentGreen,
                        selectedTextColor = colors.accentGreen,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        contacts = loadContacts(context)
                    },
                    icon = { Icon(Icons.Default.Person, contentDescription = null) },
                    label = { Text("Contacts", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.accentGreen,
                        selectedTextColor = colors.accentGreen,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = colors.textSecondary,
                        unselectedTextColor = colors.textSecondary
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
                // ======================== KEYPAD (EXACT ONE UI) ========================
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.cardBg)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Phone",
                                color = colors.textPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row {
                                IconButton(onClick = { selectedTab = 2; showSearchBar = true }) {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = colors.textPrimary)
                                }
                                IconButton(onClick = { showThemeDialog = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = null, tint = colors.textPrimary)
                                }
                            }
                        }

                        // Matching Contacts above the dialed number
                        val matches = if (dialedNumber.isEmpty()) emptyList() else contacts.filter {
                            it.number.replace(" ", "").contains(dialedNumber) ||
                                it.name.contains(dialedNumber, ignoreCase = true)
                        }.take(2)

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.Top
                        ) {
                            matches.forEachIndexed { idx, c ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onInitiateCall(c.number) }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (idx == 0) Color(0xFF7E57C2) else Color(0xFF26A69A)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = c.name.firstOrNull()?.uppercase() ?: "#",
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = c.name,
                                        color = colors.textPrimary,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = c.number,
                                        color = colors.textSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }

                        // Dialed Number Display (underlined like One UI screenshot)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dialedNumber,
                                color = colors.textPrimary,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Normal,
                                textDecoration = if (dialedNumber.isNotEmpty()) TextDecoration.Underline else TextDecoration.None,
                                maxLines = 1
                            )
                        }

                        // Clean 3x4 One UI Keypad
                        val rows = listOf(
                            listOf("1" to "oo", "2" to "ABC", "3" to "DEF"),
                            listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                            listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                            listOf("*" to "", "0" to "+", "#" to "")
                        )
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                row.forEach { (digit, sub) ->
                                    Column(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .clickable { dialedNumber += digit },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = digit,
                                            color = colors.textPrimary,
                                            fontSize = 32.sp,
                                            fontWeight = FontWeight.Normal
                                        )
                                        Text(
                                            text = sub,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Call Bar: Video Call | Green Call Button | Backspace
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 46.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                if (dialedNumber.isNotEmpty()) {
                                    onInitiateCall(dialedNumber)
                                }
                            }) {
                                Icon(
                                    Icons.Default.Videocam,
                                    contentDescription = "Video",
                                    tint = colors.accentGreen,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentGreen)
                                    .clickable { if (dialedNumber.isNotEmpty()) onInitiateCall(dialedNumber) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Call,
                                    contentDescription = "Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }

                            IconButton(onClick = {
                                if (dialedNumber.isNotEmpty()) dialedNumber = dialedNumber.dropLast(1)
                            }) {
                                Icon(
                                    Icons.Default.Backspace,
                                    contentDescription = "Delete",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }

                // ======================== RECENTS (GROUPED + FULL-STRIP SWIPE) ========================
                1 -> {
                    val displayedLogs = if (filterMissedOnly) {
                        callLogs.filter { it.type == CallLog.Calls.MISSED_TYPE }
                    } else callLogs

                    val groupedLogs = remember(displayedLogs) {
                        displayedLogs.groupBy { getDateHeader(it.date) }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.bgPrimary)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Phone",
                                color = colors.textPrimary,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row {
                                IconButton(onClick = { filterMissedOnly = !filterMissedOnly }) {
                                    Icon(
                                        Icons.Default.FilterList,
                                        contentDescription = "Filter",
                                        tint = if (filterMissedOnly) colors.accentGreen else colors.textPrimary
                                    )
                                }
                                IconButton(onClick = { selectedTab = 2; showSearchBar = true }) {
                                    Icon(Icons.Default.Search, contentDescription = "Search", tint = colors.textPrimary)
                                }
                                IconButton(onClick = { showThemeDialog = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Theme", tint = colors.textPrimary)
                                }
                            }
                        }

                        if (displayedLogs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No recent calls", color = colors.textSecondary)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                groupedLogs.forEach { (header, entries) ->
                                    item(key = "header_$header") {
                                        Text(
                                            text = header,
                                            color = colors.textSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 2.dp)
                                        )
                                    }
                                    item(key = "group_$header") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(colors.cardBg)
                                        ) {
                                            entries.forEachIndexed { index, entry ->
                                                OneUiCallLogRow(
                                                    entry = entry,
                                                    colors = colors,
                                                    isExpanded = expandedId == entry.id,
                                                    onToggleExpand = {
                                                        expandedId = if (expandedId == entry.id) null else entry.id
                                                    },
                                                    onCall = { onInitiateCall(entry.number) },
                                                    onMessage = {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse("sms:${entry.number}"))
                                                        )
                                                    },
                                                    onSave = { (context as? MainActivity)?.openAddContact(entry.number) },
                                                    onDelete = {
                                                        deleteCallLogEntry(context, entry.id)
                                                        callLogs = loadCallLogs(context)
                                                        Toast.makeText(context, "Deleted", Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                                if (index < entries.lastIndex) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(start = 48.dp, end = 16.dp),
                                                        thickness = 0.7.dp,
                                                        color = colors.divider
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ======================== CONTACTS ========================
                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.bgPrimary)
                            .padding(horizontal = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Contacts",
                                color = colors.textPrimary,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row {
                                IconButton(onClick = { (context as? MainActivity)?.openAddContact("") }) {
                                    Icon(Icons.Default.Add, contentDescription = "Add", tint = colors.textPrimary)
                                }
                                IconButton(onClick = { showThemeDialog = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Theme", tint = colors.textPrimary)
                                }
                            }
                        }

                        if (showSearchBar || searchQuery.isNotEmpty() || true) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search contacts", color = colors.textSecondary) },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary)
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accentGreen,
                                    unfocusedBorderColor = colors.divider,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                    focusedContainerColor = colors.cardBg,
                                    unfocusedContainerColor = colors.cardBg
                                )
                            )
                        }

                        val filtered = if (searchQuery.isEmpty()) contacts else contacts.filter {
                            it.name.contains(searchQuery, ignoreCase = true) || it.number.contains(searchQuery)
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.cardBg),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            items(filtered, key = { it.id }) { contact ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onInitiateCall(contact.number) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentGreen.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = contact.name.firstOrNull()?.uppercase() ?: "#",
                                            color = colors.accentGreen,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.name,
                                            color = colors.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Normal
                                        )
                                        Text(
                                            text = contact.number,
                                            color = colors.textSecondary,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                                    thickness = 0.7.dp,
                                    color = colors.divider
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Theme Picker Dialog (Auto / Light / AMOLED Dark)
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = colors.cardBg,
            titleContentColor = colors.textPrimary,
            title = { Text("App Theme") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Auto (System)", "Light Mode", "AMOLED Dark").forEachIndexed { idx, label ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    themeMode = idx
                                    prefs.edit().putInt("theme_mode", idx).apply()
                                    showThemeDialog = false
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = themeMode == idx, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, color = colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Close", color = colors.accentGreen)
                }
            }
        )
    }

    // Dual-SIM Picker
    if (pendingCallNumber != null && availableSims.isNotEmpty()) {
        val numberToCall = pendingCallNumber!!
        AlertDialog(
            onDismissRequest = { pendingCallNumber = null },
            containerColor = colors.cardBg,
            titleContentColor = colors.textPrimary,
            title = { Text("Select SIM") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableSims.forEachIndexed { index, accountHandle ->
                        val simLabel = getSimDisplayName(context, accountHandle, index + 1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.bgPrimary)
                                .clickable {
                                    pendingCallNumber = null
                                    placeCall(context, numberToCall, accountHandle)
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.SimCard, contentDescription = null, tint = colors.accentGreen)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(simLabel, color = colors.textPrimary, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingCallNumber = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
fun OneUiCallLogRow(
    entry: CallLogEntry,
    colors: OneUiColors,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit
) {
    var offsetX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    offsetX > 15f -> colors.accentGreen
                    offsetX < -15f -> colors.accentBlue
                    else -> colors.cardBg
                }
            )
    ) {
        if (offsetX > 15f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(start = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Call", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        } else if (offsetX < -15f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text("Message", color = Color.White, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.Default.Message, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .background(colors.cardBg)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                offsetX > 140f -> onCall()
                                offsetX < -140f -> onMessage()
                            }
                            offsetX = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            offsetX = (offsetX + dragAmount).coerceIn(-240f, 240f)
                        }
                    )
                }
                .clickable { onToggleExpand() }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (entry.type) {
                        CallLog.Calls.MISSED_TYPE -> Icons.Default.CallMissed
                        CallLog.Calls.OUTGOING_TYPE -> Icons.Default.CallMade
                        else -> Icons.Default.CallReceived
                    },
                    contentDescription = null,
                    tint = when (entry.type) {
                        CallLog.Calls.MISSED_TYPE -> colors.dangerRed
                        CallLog.Calls.OUTGOING_TYPE -> colors.accentGreen
                        else -> colors.accentBlue
                    },
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name.ifEmpty { entry.number },
                        color = if (entry.type == CallLog.Calls.MISSED_TYPE) colors.dangerRed else colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isExpanded) {
                        val callTypeLabel = when (entry.type) {
                            CallLog.Calls.MISSED_TYPE -> "Missed call"
                            CallLog.Calls.OUTGOING_TYPE -> "Outgoing call"
                            else -> "Incoming call"
                        }
                        Text(
                            text = "${entry.number} • $callTypeLabel, ${formatDuration(entry.duration)}",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    text = formatTime(entry.date),
                    color = if (entry.type == CallLog.Calls.MISSED_TYPE) colors.dangerRed else colors.textSecondary,
                    fontSize = 12.sp
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.accentGreen)
                            .clickable { onCall() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Call", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.accentBlue)
                            .clickable { onMessage() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Message, contentDescription = "Message", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    if (entry.name.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.divider)
                                .clickable { onSave() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = "Save", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .clickable { onDelete() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.dangerRed, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

fun getDateHeader(timestamp: Long): String {
    val cal = Calendar.getInstance()
    val today = Calendar.getInstance()
    cal.timeInMillis = timestamp
    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) - 1 -> "Yesterday"
        else -> SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(timestamp))
    }
}

fun formatTime(timestamp: Long): String {
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))
}

fun formatDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) "${m}m ${s}s" else "${s}s"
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
        arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        ),
        null, null, "${CallLog.Calls.DATE} DESC"
    )
    cursor?.use {
        var count = 0
        while (it.moveToNext() && count < 60) {
            val id = it.getString(it.getColumnIndex(CallLog.Calls._ID))
            val number = it.getString(it.getColumnIndex(CallLog.Calls.NUMBER)) ?: ""
            val name = it.getString(it.getColumnIndex(CallLog.Calls.CACHED_NAME)) ?: ""
            val type = it.getInt(it.getColumnIndex(CallLog.Calls.TYPE))
            val date = it.getLong(it.getColumnIndex(CallLog.Calls.DATE))
            val duration = it.getLong(it.getColumnIndex(CallLog.Calls.DURATION))
            list.add(CallLogEntry(id, number, name, type, date, duration))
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
