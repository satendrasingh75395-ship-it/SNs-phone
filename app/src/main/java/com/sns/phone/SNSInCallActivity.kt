package com.sns.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val CallWhite = Color.White
private val CallRed = Color(0xFFE53935)
private val CallGreen = Color(0xFF2E7D32)

private data class SNSContactInfo(
    val name: String,
    val photoUri: String?,
    val contactUri: Uri?
)

@SuppressLint("Range")
private fun findSNSContact(
    context: Context,
    number: String
): SNSContactInfo {
    if (number.isBlank()) {
        return SNSContactInfo("", null, null)
    }

    return try {
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )

        context.contentResolver.query(
            lookupUri,
            arrayOf(
                ContactsContract.PhoneLookup._ID,
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.PHOTO_URI
            ),
            null,
            null,
            null
        )?.use { cursor ->

            if (cursor.moveToFirst()) {
                val id = cursor.getLong(
                    cursor.getColumnIndexOrThrow(
                        ContactsContract.PhoneLookup._ID
                    )
                )

                val name = cursor.getString(
                    cursor.getColumnIndexOrThrow(
                        ContactsContract.PhoneLookup.DISPLAY_NAME
                    )
                ) ?: ""

                val photoIndex = cursor.getColumnIndex(
                    ContactsContract.PhoneLookup.PHOTO_URI
                )

                val photo = if (
                    photoIndex >= 0 && !cursor.isNull(photoIndex)
                ) {
                    cursor.getString(photoIndex)
                } else null

                val contactUri = Uri.withAppendedPath(
                    ContactsContract.Contacts.CONTENT_URI,
                    id.toString()
                )

                SNSContactInfo(name, photo, contactUri)
            } else {
                SNSContactInfo("", null, null)
            }
        } ?: SNSContactInfo("", null, null)

    } catch (_: Exception) {
        SNSContactInfo("", null, null)
    }
}

private fun loadContactBitmap(
    context: Context,
    photoUri: String?
): Bitmap? {
    if (photoUri.isNullOrBlank()) return null

    return try {
        context.contentResolver.openInputStream(
            Uri.parse(photoUri)
        )?.use {
            BitmapFactory.decodeStream(it)
        }
    } catch (_: Exception) {
        null
    }
}

class SNSInCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        setContent {
            MaterialTheme {
                SNSCallScreen(
                    context = this,
                    onFinish = { finish() }
                )
            }
        }
    }
}

@Composable
private fun SNSCallScreen(
    context: Context,
    onFinish: () -> Unit
) {
    val call by SNSActiveCall.currentCall
    val callState by SNSActiveCall.callState
    val callEnded by SNSActiveCall.callEnded

    var lastNumber by remember {
        mutableStateOf(SNSActiveCall.lastNumber.value)
    }

    var showKeypad by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEdgeSettings by remember { mutableStateOf(false) }
    var showAlertSettings by remember { mutableStateOf(false) }
    var tagText by remember { mutableStateOf("") }

    var edgeSettings by remember {
        mutableStateOf(loadEdgeSettings(context))
    }

    val prefs = remember {
        context.getSharedPreferences(
            "sns_phone",
            Context.MODE_PRIVATE
        )
    }

    var ringtoneEnabled by remember {
        mutableStateOf(prefs.getBoolean("incoming_ringtone", true))
    }

    var vibrationEnabled by remember {
        mutableStateOf(prefs.getBoolean("incoming_vibration", true))
    }

    val number =
        call?.details?.handle?.schemeSpecificPart
            ?: SNSActiveCall.lastNumber.value
            ?: lastNumber

    val contact = remember(number) {
        findSNSContact(context, number)
    }

    val contactPhoto = remember(contact.photoUri) {
        loadContactBitmap(context, contact.photoUri)
    }

    val displayName = contact.name.ifBlank {
        number.ifBlank { "Unknown" }
    }

    LaunchedEffect(number) {
        if (number.isNotBlank()) {
            lastNumber = number
        }
    }

    // कॉल कटने के 4.5 सेकंड बाद स्क्रीन अपने आप बंद हो जाएगी
    LaunchedEffect(callEnded) {
        if (callEnded) {
            delay(4500)
            onFinish()
        }
    }

    val ringing = callState == Call.STATE_RINGING

    val dialing =
        callState == Call.STATE_DIALING ||
            callState == Call.STATE_CONNECTING

    val holding = callState == Call.STATE_HOLDING
    val active = callState == Call.STATE_ACTIVE

    var callSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(callState) {
        if (active || holding) {
            while (true) {
                delay(1000)
                callSeconds++
            }
        }
    }

    // Incoming call ringtone and vibration
    DisposableEffect(ringing, ringtoneEnabled, vibrationEnabled) {
        var ringtone: Ringtone? = null
        var vibrator: Vibrator? = null

        if (ringing) {
            if (ringtoneEnabled) {
                try {
                    val uri = RingtoneManager.getDefaultUri(
                        RingtoneManager.TYPE_RINGTONE
                    )

                    ringtone = RingtoneManager.getRingtone(
                        context,
                        uri
                    )

                    ringtone?.play()
                } catch (_: Exception) {
                }
            }

            if (vibrationEnabled) {
                try {
                    vibrator = context.getSystemService(
                        Context.VIBRATOR_SERVICE
                    ) as Vibrator

                    if (vibrator.hasVibrator()) {
                        vibrator.vibrate(
                            VibrationEffect.createWaveform(
                                longArrayOf(0, 700, 500),
                                0
                            )
                        )
                    }
                } catch (_: Exception) {
                }
            }
        }

        onDispose {
            try {
                ringtone?.stop()
                vibrator?.cancel()
            } catch (_: Exception) {
            }
        }
    }

    if (callEnded) {
        Box(Modifier.fillMaxSize()) {
            CallEndedScreen(
                context = context,
                number = lastNumber,
                displayName = displayName,
                contactUri = contact.contactUri,
                onTag = { showTagDialog = true },
                onFinish = onFinish
            )

            val visible = rememberEdgeLightingVisible(
                "call-ended",
                edgeSettings,
                edgeSettings.callEnd
            )

            if (visible) {
                EdgeLightingOverlay(
                    settings = edgeSettings,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showTagDialog) {
            AlertDialog(
                onDismissRequest = { showTagDialog = false },
                title = { Text("Add tag") },
                text = {
                    OutlinedTextField(
                        value = tagText,
                        onValueChange = { tagText = it },
                        label = { Text("Tag name") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            prefs.edit()
                                .putString("tag_$lastNumber", tagText)
                                .apply()

                            showTagDialog = false

                            Toast.makeText(
                                context,
                                "Tag saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showTagDialog = false }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showEdgeSettings) {
            EdgeLightingSettingsDialog(
                context = context,
                current = edgeSettings,
                onSave = {
                    edgeSettings = it
                    showEdgeSettings = false
                },
                onDismiss = { showEdgeSettings = false }
            )
        }

        return
    }

    val screenKey = if (ringing) "incoming" else "outgoing"

    val lightingEnabled = if (ringing) {
        edgeSettings.incoming
    } else {
        edgeSettings.outgoing
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A237E),
                        Color(0xFF0D47A1),
                        Color(0xFF0A0E21)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "SNS PHONE",
                        color = CallWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Box {
                        IconButton(
                            onClick = { showSettings = true }
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "Settings",
                                tint = Color.White
                            )
                        }

                        DropdownMenu(
                            expanded = showSettings,
                            onDismissRequest = { showSettings = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edge Lighting Settings") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.LightMode,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showSettings = false
                                    showEdgeSettings = true
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Incoming Alert Settings") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Notifications,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showSettings = false
                                    showAlertSettings = true
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(26.dp))

                if (contactPhoto != null) {
                    Image(
                        bitmap = contactPhoto.asImageBitmap(),
                        contentDescription = "Contact photo",
                        modifier = Modifier
                            .size(115.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(115.dp)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF42A5F5), Color(0xFFAB47BC))
                                ),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            displayName.firstOrNull()?.uppercase() ?: "?",
                            color = CallWhite,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    displayName,
                    color = CallWhite,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold
                )

                if (contact.name.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))

                    Text(
                        number,
                        color = Color(0xFFE0E0E0),
                        fontSize = 16.sp
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    when {
                        ringing -> "Incoming call"
                        dialing -> "Calling..."
                        holding -> "Call on hold"
                        active -> formatCallTime(callSeconds)
                        else -> "Connecting..."
                    },
                    color = Color(0xFF80D8FF),
                    fontSize = 17.sp
                )
            }

            if (showKeypad) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    listOf(
                        listOf('1', '2', '3'),
                        listOf('4', '5', '6'),
                        listOf('7', '8', '9'),
                        listOf('*', '0', '#')
                    ).forEach { row ->
                        Row {
                            row.forEach { digit ->
                                TextButton(
                                    onClick = {
                                        call?.let {
                                            SNSInCallService.instance
                                                ?.sendDtmf(it, digit)
                                        }
                                    },
                                    modifier = Modifier.size(65.dp)
                                ) {
                                    Text(
                                        digit.toString(),
                                        color = CallWhite,
                                        fontSize = 27.sp
                                    )
                                }
                            }
                        }
                    }

                    TextButton(
                        onClick = { showKeypad = false }
                    ) {
                        Text("Hide keypad", color = CallWhite)
                    }
                }
            } else if (!ringing) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ActiveControl(
                            label = "Mute",
                            icon = if (SNSActiveCall.muted.value)
                                Icons.Filled.MicOff
                            else Icons.Filled.Mic,
                            active = SNSActiveCall.muted.value,
                            accentColor = Color(0xFF1E88E5)
                        ) {
                            SNSInCallService.instance?.mute(
                                !SNSActiveCall.muted.value
                            )
                        }

                        ActiveControl(
                            label = "Keypad",
                            icon = Icons.Filled.Dialpad,
                            active = false,
                            accentColor = Color(0xFF00ACC1)
                        ) {
                            showKeypad = true
                        }

                        ActiveControl(
                            label = "Speaker",
                            icon = Icons.Filled.VolumeUp,
                            active = SNSActiveCall.isSpeakerOn.value,
                            accentColor = Color(0xFF43A047)
                        ) {
                            SNSInCallService.instance?.speaker(
                                !SNSActiveCall.isSpeakerOn.value
                            )
                        }

                        ActiveControl(
                            label = "Hold",
                            icon = Icons.Filled.Pause,
                            active = holding,
                            accentColor = Color(0xFFFB8C00)
                        ) {
                            call?.let {
                                SNSInCallService.instance?.hold(it)
                            }
                        }
                    }

                    Spacer(Modifier.height(26.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ActiveControl(
                            label = "Bluetooth",
                            icon = Icons.Filled.Bluetooth,
                            active = false,
                            accentColor = Color(0xFF3949AB)
                        ) {
                            Toast.makeText(
                                context,
                                "Bluetooth audio is controlled by phone",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        ActiveControl(
                            label = "Add Call",
                            icon = Icons.Filled.PersonAdd,
                            active = false,
                            accentColor = Color(0xFF8E24AA)
                        ) {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_DIAL)
                                )
                            } catch (_: Exception) {
                                Toast.makeText(
                                    context,
                                    "Cannot open dialer",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        ActiveControl(
                            label = "Video Call",
                            icon = Icons.Filled.Videocam,
                            active = false,
                            accentColor = Color(0xFF00897B)
                        ) {
                            Toast.makeText(
                                context,
                                "Video calling depends on phone support",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        ActiveControl(
                            label = "Call Record",
                            icon = Icons.Filled.FiberManualRecord,
                            active = false,
                            accentColor = Color(0xFFE53935)
                        ) {
                            Toast.makeText(
                                context,
                                "Recording service needs to be connected",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }

            if (ringing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ActionCircle(
                        "Decline",
                        Icons.Filled.CallEnd,
                        CallRed
                    ) {
                        call?.let {
                            SNSInCallService.instance?.reject(it)
                        }
                    }

                    ActionCircle(
                        "Answer",
                        Icons.Filled.Call,
                        CallGreen
                    ) {
                        call?.let {
                            SNSInCallService.instance?.answer(it)
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.padding(bottom = 10.dp)) {
                    ActionCircle(
                        "End Call",
                        Icons.Filled.CallEnd,
                        CallRed
                    ) {
                        call?.let {
                            SNSInCallService.instance?.endCall(it)
                        }
                    }
                }
            }
        }

        val showLighting = rememberEdgeLightingVisible(
            screenKey,
            edgeSettings,
            lightingEnabled
        )

        if (showLighting) {
            EdgeLightingOverlay(
                settings = edgeSettings,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showEdgeSettings) {
        EdgeLightingSettingsDialog(
            context = context,
            current = edgeSettings,
            onSave = {
                edgeSettings = it
                showEdgeSettings = false
            },
            onDismiss = { showEdgeSettings = false }
        )
    }

    if (showAlertSettings) {
        AlertDialog(
            onDismissRequest = { showAlertSettings = false },
            title = { Text("Incoming Call Alerts") },
            text = {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ringtone")
                        Switch(
                            checked = ringtoneEnabled,
                            onCheckedChange = {
                                ringtoneEnabled = it
                                prefs.edit()
                                    .putBoolean("incoming_ringtone", it)
                                    .apply()
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vibration")
                        Switch(
                            checked = vibrationEnabled,
                            onCheckedChange = {
                                vibrationEnabled = it
                                prefs.edit()
                                    .putBoolean("incoming_vibration", it)
                                    .apply()
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAlertSettings = false }
                ) {
                    Text("Done")
                }
            }
        )
    }
}

private fun formatCallTime(seconds: Int): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60

    return String.format(
        java.util.Locale.getDefault(),
        "%02d:%02d",
        minutes,
        remainingSeconds
    )
}

@Composable
private fun CallEndedScreen(
    context: Context,
    number: String,
    displayName: String,
    contactUri: Uri?,
    onTag: () -> Unit,
    onFinish: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(18.dp))

        Text(
            "Call ended",
            color = Color(0xFFB71C1C),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(60.dp))

        Text(
            displayName.ifBlank {
                number.ifBlank { "Unknown" }
            },
            color = Color.Black,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        if (displayName.isNotBlank() && displayName != number) {
            Text(
                number,
                color = Color.DarkGray,
                fontSize = 16.sp
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            EndAction("Block") {
                try {
                    context.startActivity(
                        Intent("android.settings.MANAGE_BLOCKED_NUMBERS")
                    )
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        "Blocked numbers setting unavailable",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            if (contactUri != null) {
                EndAction("Edit Contact") {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_EDIT, contactUri)
                        )
                    } catch (_: Exception) {
                        Toast.makeText(
                            context,
                            "Cannot edit contact",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                EndAction("Add to Contacts") {
                    try {
                        val intent = Intent(
                            Intent.ACTION_INSERT,
                            ContactsContract.Contacts.CONTENT_URI
                        ).apply {
                            type = ContactsContract.Contacts.CONTENT_TYPE
                            putExtra(
                                ContactsContract.Intents.Insert.PHONE,
                                number
                            )
                        }

                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(
                            context,
                            "Cannot open contacts",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            EndAction("Add tag", onTag)
        }

        Spacer(Modifier.height(45.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            EndRoundButton(
                label = "Call",
                icon = Icons.Filled.Call,
                color = Color(0xFF1B9E5A)
            ) {
                startCall(context, number, false)
                onFinish()
            }

            EndRoundButton(
                label = "Message",
                icon = Icons.Filled.Message,
                color = Color(0xFF2196F3)
            ) {
                try {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_SENDTO,
                            Uri.fromParts("smsto", number, null)
                        )
                    )
                    onFinish()
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        "Cannot open messages",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            EndRoundButton(
                label = "Video",
                icon = Icons.Filled.Videocam,
                color = Color(0xFF2E7D32)
            ) {
                startCall(context, number, true)
                onFinish()
            }
        }

        Spacer(Modifier.weight(1f))
    }
}

private fun startCall(
    context: Context,
    number: String,
    video: Boolean
) {
    if (number.isBlank()) return

    val hasPermission =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

    val intent = Intent(
        if (hasPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL,
        Uri.fromParts("tel", number, null)
    )

    if (video) {
        intent.putExtra(
            TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE,
            VideoProfile.STATE_BIDIRECTIONAL
        )
    }

    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            "Unable to start call",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
private fun EndAction(
    label: String,
    onClick: () -> Unit
) {
    TextButton(onClick = onClick) {
        Text(label, color = Color.DarkGray)
    }
}

@Composable
private fun EndRoundButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick,
            modifier = Modifier.size(65.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = color,
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = label,
            color = Color.DarkGray,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun ActiveControl(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.width(76.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier.size(58.dp),
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (active) accentColor else accentColor.copy(alpha = 0.45f),
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(25.dp)
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ActionCircle(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick,
            modifier = Modifier.size(70.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = color,
                contentColor = Color.White
            ),
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(label, color = Color.White)
    }
}
