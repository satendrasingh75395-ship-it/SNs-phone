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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val CallWhite = Color.White
private val CallRed = Color(0xFFE53935)
private val CallGreen = Color(0xFF2E7D32)

// ==================== Edge Lighting Settings Model ====================

enum class SNSEdgeEffect(val title: String) {
    BUBBLE("Bubble"),
    MULTICOLOUR("Multicolour"),
    GLOW("Glow"),
    GLITTER("Glitter"),
    ECLIPSE("Eclipse"),
    ECHO("Echo"),
    SPOTLIGHT("Spotlight")
}

data class SNSEdgeSettings(
    val effect: SNSEdgeEffect = SNSEdgeEffect.SPOTLIGHT,
    val primaryColor: Int = 0xFF1E88E5.toInt(),
    val widthDp: Float = 6f,
    val incoming: Boolean = true,
    val outgoing: Boolean = true,
    val callEnd: Boolean = true
)

private fun loadSNSEdgeSettings(context: Context): SNSEdgeSettings {
    val prefs = context.getSharedPreferences("sns_edge_lighting", Context.MODE_PRIVATE)
    val effectName = prefs.getString("effect", SNSEdgeEffect.SPOTLIGHT.name)
    val effect = runCatching { SNSEdgeEffect.valueOf(effectName ?: "") }
        .getOrDefault(SNSEdgeEffect.SPOTLIGHT)
    return SNSEdgeSettings(
        effect = effect,
        primaryColor = prefs.getInt("color", 0xFF1E88E5.toInt()),
        widthDp = prefs.getFloat("width", 6f),
        incoming = prefs.getBoolean("incoming", true),
        outgoing = prefs.getBoolean("outgoing", true),
        callEnd = prefs.getBoolean("call_end", true)
    )
}

private fun saveSNSEdgeSettings(context: Context, settings: SNSEdgeSettings) {
    context.getSharedPreferences("sns_edge_lighting", Context.MODE_PRIVATE)
        .edit()
        .putString("effect", settings.effect.name)
        .putInt("color", settings.primaryColor)
        .putFloat("width", settings.widthDp)
        .putBoolean("incoming", settings.incoming)
        .putBoolean("outgoing", settings.outgoing)
        .putBoolean("call_end", settings.callEnd)
        .apply()
}

// ==================== Edge Lighting Overlay ====================

@Composable
private fun SNSEdgeLightingOverlay(
    settings: SNSEdgeSettings,
    modifier: Modifier = Modifier
) {
    val baseColor = Color(settings.primaryColor)
    Canvas(modifier = modifier) {
        val strokePx = settings.widthDp.dp.toPx()
        val corner = CornerRadius(32.dp.toPx(), 32.dp.toPx())

        when (settings.effect) {
            SNSEdgeEffect.SPOTLIGHT -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(baseColor.copy(alpha = 0.7f), Color.Transparent),
                        center = Offset(size.width / 2f, 0f),
                        radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width / 2f, 0f)
                )
            }
            SNSEdgeEffect.ECLIPSE -> {
                drawCircle(
                    color = baseColor.copy(alpha = 0.45f),
                    radius = size.width * 0.28f,
                    center = Offset(size.width / 2f, 0f)
                )
                drawCircle(
                    color = baseColor.copy(alpha = 0.8f),
                    radius = size.width * 0.14f,
                    center = Offset(size.width / 2f, 0f)
                )
            }
            SNSEdgeEffect.ECHO -> {
                for (i in 0..2) {
                    val xOff = (10f + i * 16f).dp.toPx()
                    drawLine(
                        color = baseColor.copy(alpha = 0.9f - i * 0.25f),
                        start = Offset(xOff, size.height * 0.25f),
                        end = Offset(xOff, size.height * 0.75f),
                        strokeWidth = strokePx * 0.6f
                    )
                    drawLine(
                        color = baseColor.copy(alpha = 0.9f - i * 0.25f),
                        start = Offset(size.width - xOff, size.height * 0.25f),
                        end = Offset(size.width - xOff, size.height * 0.75f),
                        strokeWidth = strokePx * 0.6f
                    )
                }
            }
            SNSEdgeEffect.MULTICOLOUR, SNSEdgeEffect.GLITTER -> {
                val rainbow = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF2196F3),
                        Color(0xFF00E676),
                        Color(0xFFFFEB3B),
                        Color(0xFFFF5722),
                        Color(0xFFE040FB)
                    )
                )
                drawRoundRect(
                    brush = rainbow,
                    style = Stroke(width = strokePx),
                    cornerRadius = corner
                )
            }
            SNSEdgeEffect.GLOW -> {
                drawRoundRect(
                    color = baseColor.copy(alpha = 0.35f),
                    style = Stroke(width = strokePx * 2.5f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = baseColor,
                    style = Stroke(width = strokePx),
                    cornerRadius = corner
                )
            }
            SNSEdgeEffect.BUBBLE -> {
                drawRoundRect(
                    color = baseColor,
                    style = Stroke(width = strokePx),
                    cornerRadius = corner
                )
                val positions = listOf(0.2f, 0.35f, 0.5f, 0.65f, 0.8f)
                positions.forEachIndexed { idx, frac ->
                    drawCircle(
                        color = baseColor.copy(alpha = 0.8f),
                        radius = (if (idx % 2 == 0) 6f else 4f).dp.toPx(),
                        center = Offset(28.dp.toPx(), size.height * frac)
                    )
                }
            }
        }
    }
}

// ==================== Samsung-Style Edge Lighting Dialog ====================

@Composable
private fun SNSEdgeSettingsDialog(
    context: Context,
    current: SNSEdgeSettings,
    onSave: (SNSEdgeSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Effect, 1=Colour, 2=Advanced
    var draft by remember { mutableStateOf(current) }

    val tabs = listOf("Effect", "Colour", "Advanced")
    val colorOptions = listOf(
        0xFF1E88E5.toInt(), // नीला
        0xFF00ACC1.toInt(), // सियान
        0xFF43A047.toInt(), // हरा
        0xFFFB8C00.toInt(), // नारंगी
        0xFFE53935.toInt(), // लाल
        0xFF8E24AA.toInt(), // बैंगनी
        0xFFE91E63.toInt()  // गुलाबी
    )

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF1C1C1E))
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            // ऊपर के 3 टैब: Effect, Colour, Advanced
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = selectedTab == index
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (isSelected) Modifier.border(
                                    width = 1.5.dp,
                                    color = Color.White,
                                    shape = RoundedCornerShape(50)
                                ) else Modifier
                            )
                            .clickable { selectedTab = index }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = if (isSelected) Color.White else Color(0xFFB0B0B0),
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            when (selectedTab) {
                0 -> {
                    // Effect टैब: 7 इफेक्ट्स का ग्रिड (4 + 3)
                    val row1 = listOf(
                        SNSEdgeEffect.BUBBLE,
                        SNSEdgeEffect.MULTICOLOUR,
                        SNSEdgeEffect.GLOW,
                        SNSEdgeEffect.GLITTER
                    )
                    val row2 = listOf(
                        SNSEdgeEffect.ECLIPSE,
                        SNSEdgeEffect.ECHO,
                        SNSEdgeEffect.SPOTLIGHT
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        row1.forEach { effect ->
                            EffectTile(
                                effect = effect,
                                selected = draft.effect == effect,
                                accentColor = Color(draft.primaryColor),
                                onClick = { draft = draft.copy(effect = effect) }
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        row2.forEach { effect ->
                            EffectTile(
                                effect = effect,
                                selected = draft.effect == effect,
                                accentColor = Color(draft.primaryColor),
                                onClick = { draft = draft.copy(effect = effect) }
                            )
                        }
                    }
                }

                1 -> {
                    // Colour टैब
                    Text(
                        text = "Choose Edge Colour",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        colorOptions.forEach { col ->
                            val isSelected = draft.primaryColor == col
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(col))
                                    .then(
                                        if (isSelected) Modifier.border(2.5.dp, Color.White, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { draft = draft.copy(primaryColor = col) }
                            )
                        }
                    }
                }

                2 -> {
                    // Advanced टैब
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Width: ${draft.widthDp.toInt()} dp",
                            color = Color.White,
                            fontSize = 13.sp
                        )
                        Slider(
                            value = draft.widthDp,
                            onValueChange = { draft = draft.copy(widthDp = it) },
                            valueRange = 2f..14f
                        )
                        SettingSwitchRow("Incoming Call", draft.incoming) {
                            draft = draft.copy(incoming = it)
                        }
                        SettingSwitchRow("Outgoing Call", draft.outgoing) {
                            draft = draft.copy(outgoing = it)
                        }
                        SettingSwitchRow("Call Ended", draft.callEnd) {
                            draft = draft.copy(callEnd = it)
                        }
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            // नीचे के Cancel और Done बटन
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Cancel",
                        color = Color(0xFF4C8DF6),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                TextButton(
                    onClick = {
                        saveSNSEdgeSettings(context, draft)
                        onSave(draft)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Done",
                        color = Color(0xFF4C8DF6),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EffectTile(
    effect: SNSEdgeEffect,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .then(
                    if (selected) Modifier.border(
                        width = 2.dp,
                        color = Color.White,
                        shape = RoundedCornerShape(14.dp)
                    ) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (effect) {
                    SNSEdgeEffect.BUBBLE -> {
                        drawRoundRect(
                            color = accentColor,
                            style = Stroke(width = 2.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                        drawCircle(accentColor, radius = 3.dp.toPx(), center = Offset(size.width * 0.25f, size.height * 0.35f))
                        drawCircle(accentColor, radius = 2.5.dp.toPx(), center = Offset(size.width * 0.45f, size.height * 0.5f))
                        drawCircle(accentColor, radius = 3.5.dp.toPx(), center = Offset(size.width * 0.28f, size.height * 0.65f))
                    }
                    SNSEdgeEffect.MULTICOLOUR -> {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(Color(0xFF2196F3), Color(0xFF4CAF50), Color(0xFFFFEB3B))
                            ),
                            style = Stroke(width = 2.5.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                    }
                    SNSEdgeEffect.GLOW -> {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.4f),
                            style = Stroke(width = 6.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                        drawRoundRect(
                            color = accentColor,
                            style = Stroke(width = 2.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                    }
                    SNSEdgeEffect.GLITTER -> {
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(Color(0xFF00E676), Color(0xFFFFEB3B), Color(0xFFE040FB))
                            ),
                            style = Stroke(width = 2.5.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                    }
                    SNSEdgeEffect.ECLIPSE -> {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.4f),
                            radius = size.width * 0.38f,
                            center = Offset(size.width / 2f, 0f)
                        )
                        drawCircle(
                            color = accentColor,
                            radius = size.width * 0.18f,
                            center = Offset(size.width / 2f, 0f)
                        )
                    }
                    SNSEdgeEffect.ECHO -> {
                        for (i in 0..2) {
                            val x = (8f + i * 5f).dp.toPx()
                            drawLine(accentColor.copy(alpha = 1f - i * 0.25f), Offset(x, size.height * 0.2f), Offset(x, size.height * 0.8f), 2.dp.toPx())
                            drawLine(accentColor.copy(alpha = 1f - i * 0.25f), Offset(size.width - x, size.height * 0.2f), Offset(size.width - x, size.height * 0.8f), 2.dp.toPx())
                        }
                    }
                    SNSEdgeEffect.SPOTLIGHT -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(accentColor, Color.Transparent),
                                center = Offset(size.width / 2f, 0f),
                                radius = size.width * 0.65f
                            ),
                            radius = size.width * 0.65f,
                            center = Offset(size.width / 2f, 0f)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = effect.title,
            color = if (selected) Color.White else Color(0xFFB0B0B0),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

// ==================== Contact Helper ====================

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
    if (number.isBlank()) return SNSContactInfo("", null, null)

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
            null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(ContactsContract.PhoneLookup._ID))
                val name = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.PhoneLookup.DISPLAY_NAME)) ?: ""
                val photoIndex = cursor.getColumnIndex(ContactsContract.PhoneLookup.PHOTO_URI)
                val photo = if (photoIndex >= 0 && !cursor.isNull(photoIndex)) cursor.getString(photoIndex) else null
                val contactUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, id.toString())
                SNSContactInfo(name, photo, contactUri)
            } else SNSContactInfo("", null, null)
        } ?: SNSContactInfo("", null, null)
    } catch (_: Exception) {
        SNSContactInfo("", null, null)
    }
}

private fun loadContactBitmap(context: Context, photoUri: String?): Bitmap? {
    if (photoUri.isNullOrBlank()) return null
    return try {
        context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
            BitmapFactory.decodeStream(it)
        }
    } catch (_: Exception) {
        null
    }
}

// ==================== Activity ====================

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

    var lastNumber by remember { mutableStateOf(SNSActiveCall.lastNumber.value) }
    var showKeypad by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEdgeSettings by remember { mutableStateOf(false) }
    var showAlertSettings by remember { mutableStateOf(false) }
    var tagText by remember { mutableStateOf("") }

    var edgeSettings by remember { mutableStateOf(loadSNSEdgeSettings(context)) }

    val prefs = remember { context.getSharedPreferences("sns_phone", Context.MODE_PRIVATE) }
    var ringtoneEnabled by remember { mutableStateOf(prefs.getBoolean("incoming_ringtone", true)) }
    var vibrationEnabled by remember { mutableStateOf(prefs.getBoolean("incoming_vibration", true)) }

    val number = call?.details?.handle?.schemeSpecificPart ?: SNSActiveCall.lastNumber.value ?: lastNumber
    val contact = remember(number) { findSNSContact(context, number) }
    val contactPhoto = remember(contact.photoUri) { loadContactBitmap(context, contact.photoUri) }
    val displayName = contact.name.ifBlank { number.ifBlank { "Unknown" } }

    LaunchedEffect(number) {
        if (number.isNotBlank()) lastNumber = number
    }

    // कॉल कटने के 4.5 सेकंड बाद स्क्रीन अपने आप बंद हो जाएगी
    LaunchedEffect(callEnded) {
        if (callEnded) {
            delay(4500)
            onFinish()
        }
    }

    val ringing = callState == Call.STATE_RINGING
    val dialing = callState == Call.STATE_DIALING || callState == Call.STATE_CONNECTING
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

    DisposableEffect(ringing, ringtoneEnabled, vibrationEnabled) {
        var ringtone: Ringtone? = null
        var vibrator: Vibrator? = null
        if (ringing) {
            if (ringtoneEnabled) {
                try {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ringtone = RingtoneManager.getRingtone(context, uri)
                    ringtone?.play()
                } catch (_: Exception) {}
            }
            if (vibrationEnabled) {
                try {
                    vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (vibrator.hasVibrator()) {
                        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
                    }
                } catch (_: Exception) {}
            }
        }
        onDispose {
            try {
                ringtone?.stop()
                vibrator?.cancel()
            } catch (_: Exception) {}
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
            if (edgeSettings.callEnd) {
                SNSEdgeLightingOverlay(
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
                    TextButton(onClick = {
                        prefs.edit().putString("tag_$lastNumber", tagText).apply()
                        showTagDialog = false
                        Toast.makeText(context, "Tag saved", Toast.LENGTH_SHORT).show()
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showTagDialog = false }) { Text("Cancel") }
                }
            )
        }

        if (showEdgeSettings) {
            SNSEdgeSettingsDialog(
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

    val lightingEnabled = if (ringing) edgeSettings.incoming else edgeSettings.outgoing

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A237E), Color(0xFF0D47A1), Color(0xFF0A0E21))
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
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SNS PHONE", color = CallWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Box {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Settings", tint = Color.White)
                        }
                        DropdownMenu(expanded = showSettings, onDismissRequest = { showSettings = false }) {
                            DropdownMenuItem(
                                text = { Text("Edge Lighting Settings") },
                                leadingIcon = { Icon(Icons.Filled.LightMode, contentDescription = null) },
                                onClick = {
                                    showSettings = false
                                    showEdgeSettings = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Incoming Alert Settings") },
                                leadingIcon = { Icon(Icons.Filled.Notifications, contentDescription = null) },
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
                        modifier = Modifier.size(115.dp).clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(115.dp)
                            .background(Brush.linearGradient(listOf(Color(0xFF42A5F5), Color(0xFFAB47BC))), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(displayName.firstOrNull()?.uppercase() ?: "?", color = CallWhite, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(displayName, color = CallWhite, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                if (contact.name.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(number, color = Color(0xFFE0E0E0), fontSize = 16.sp)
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    listOf(
                        listOf('1', '2', '3'),
                        listOf('4', '5', '6'),
                        listOf('7', '8', '9'),
                        listOf('*', '0', '#')
                    ).forEach { row ->
                        Row {
                            row.forEach { digit ->
                                TextButton(
                                    onClick = { call?.let { SNSInCallService.instance?.sendDtmf(it, digit) } },
                                    modifier = Modifier.size(65.dp)
                                ) { Text(digit.toString(), color = CallWhite, fontSize = 27.sp) }
                            }
                        }
                    }
                    TextButton(onClick = { showKeypad = false }) { Text("Hide keypad", color = CallWhite) }
                }
            } else if (!ringing) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ActiveControl("Mute", if (SNSActiveCall.muted.value) Icons.Filled.MicOff else Icons.Filled.Mic, SNSActiveCall.muted.value, Color(0xFF1E88E5)) {
                            SNSInCallService.instance?.mute(!SNSActiveCall.muted.value)
                        }
                        ActiveControl("Keypad", Icons.Filled.Dialpad, false, Color(0xFF00ACC1)) { showKeypad = true }
                        ActiveControl("Speaker", Icons.Filled.VolumeUp, SNSActiveCall.isSpeakerOn.value, Color(0xFF43A047)) {
                            SNSInCallService.instance?.speaker(!SNSActiveCall.isSpeakerOn.value)
                        }
                        ActiveControl("Hold", Icons.Filled.Pause, holding, Color(0xFFFB8C00)) {
                            call?.let { SNSInCallService.instance?.hold(it) }
                        }
                    }
                    Spacer(Modifier.height(26.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ActiveControl("Bluetooth", Icons.Filled.Bluetooth, false, Color(0xFF3949AB)) {
                            Toast.makeText(context, "Bluetooth audio is controlled by phone", Toast.LENGTH_SHORT).show()
                        }
                        ActiveControl("Add Call", Icons.Filled.PersonAdd, false, Color(0xFF8E24AA)) {
                            try { context.startActivity(Intent(Intent.ACTION_DIAL)) } catch (_: Exception) {
                                Toast.makeText(context, "Cannot open dialer", Toast.LENGTH_SHORT).show()
                            }
                        }
                        ActiveControl("Video Call", Icons.Filled.Videocam, false, Color(0xFF00897B)) {
                            Toast.makeText(context, "Video calling depends on phone support", Toast.LENGTH_SHORT).show()
                        }
                        ActiveControl("Call Record", Icons.Filled.FiberManualRecord, false, Color(0xFFE53935)) {
                            Toast.makeText(context, "Recording service needs to be connected", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            if (ringing) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ActionCircle("Decline", Icons.Filled.CallEnd, CallRed) {
                        call?.let { SNSInCallService.instance?.reject(it) }
                    }
                    ActionCircle("Answer", Icons.Filled.Call, CallGreen) {
                        call?.let { SNSInCallService.instance?.answer(it) }
                    }
                }
            } else {
                Box(modifier = Modifier.padding(bottom = 10.dp)) {
                    ActionCircle("End Call", Icons.Filled.CallEnd, CallRed) {
                        call?.let { SNSInCallService.instance?.endCall(it) }
                    }
                }
            }
        }

        if (lightingEnabled) {
            SNSEdgeLightingOverlay(
                settings = edgeSettings,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showEdgeSettings) {
        SNSEdgeSettingsDialog(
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
                        Switch(checked = ringtoneEnabled, onCheckedChange = {
                            ringtoneEnabled = it
                            prefs.edit().putBoolean("incoming_ringtone", it).apply()
                        })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vibration")
                        Switch(checked = vibrationEnabled, onCheckedChange = {
                            vibrationEnabled = it
                            prefs.edit().putBoolean("incoming_vibration", it).apply()
                        })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAlertSettings = false }) { Text("Done") }
            }
        )
    }
}

private fun formatCallTime(seconds: Int): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes, remainingSeconds)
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
        Text("Call ended", color = Color(0xFFB71C1C), fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(60.dp))
        Text(displayName.ifBlank { number.ifBlank { "Unknown" } }, color = Color.Black, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        if (displayName.isNotBlank() && displayName != number) {
            Text(number, color = Color.DarkGray, fontSize = 16.sp)
        }
        Spacer(Modifier.weight(1f))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EndAction("Block") {
                try { context.startActivity(Intent("android.settings.MANAGE_BLOCKED_NUMBERS")) } catch (_: Exception) {
                    Toast.makeText(context, "Blocked numbers setting unavailable", Toast.LENGTH_SHORT).show()
                }
            }
            if (contactUri != null) {
                EndAction("Edit Contact") {
                    try { context.startActivity(Intent(Intent.ACTION_EDIT, contactUri)) } catch (_: Exception) {
                        Toast.makeText(context, "Cannot edit contact", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                EndAction("Add to Contacts") {
                    try {
                        val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
                            type = ContactsContract.Contacts.CONTENT_TYPE
                            putExtra(ContactsContract.Intents.Insert.PHONE, number)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Cannot open contacts", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            EndAction("Add tag", onTag)
        }

        Spacer(Modifier.height(45.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            EndRoundButton("Call", Icons.Filled.Call, Color(0xFF1B9E5A)) {
                startCall(context, number, false)
                onFinish()
            }
            EndRoundButton("Message", Icons.Filled.Message, Color(0xFF2196F3)) {
                try {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
                    onFinish()
                } catch (_: Exception) {
                    Toast.makeText(context, "Cannot open messages", Toast.LENGTH_SHORT).show()
                }
            }
            EndRoundButton("Video", Icons.Filled.Videocam, Color(0xFF2E7D32)) {
                startCall(context, number, true)
                onFinish()
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

private fun startCall(context: Context, number: String, video: Boolean) {
    if (number.isBlank()) return
    val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    val intent = Intent(
        if (hasPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL,
        Uri.fromParts("tel", number, null)
    )
    if (video) {
        intent.putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "Unable to start call", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun EndAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = Color.DarkGray) }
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
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(text = label, color = Color.DarkGray, fontSize = 12.sp)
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
    Column(modifier = Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(25.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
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
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White)
    }
}
