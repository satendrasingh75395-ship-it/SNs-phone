
package com.sns.phone

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.telecom.Call
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private const val SNS_BG_PREF = "sns_call_background"
private const val SNS_PHOTO_URI = "photo_uri"
private const val SNS_VIDEO_URI = "video_uri"

private val SNSBlue = Color(0xFF2196F3)
private val SNSPurple = Color(0xFF8E44AD)
private val SNSGreen = Color(0xFF16B978)
private val SNSRed = Color(0xFFE53945)
private val SNSDark = Color(0xFF101820)
private val SNSGlass = Color(0x88313B50)

private object SNSCallBackgroundState {
    val photoUri = mutableStateOf<String?>(null)
    val videoUri = mutableStateOf<String?>(null)
    var loaded = false
}

class SNSInCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        setContent {
            MaterialTheme {
                SNSCallScreen()
            }
        }
    }
}

@Composable
private fun SNSCallScreen() {
    val context = LocalContext.current

    val call by SNSActiveCall.currentCall
    val callEnded by SNSActiveCall.callEnded

    val number = call?.details?.handle?.schemeSpecificPart
        ?: SNSActiveCall.lastNumber.value.ifBlank {
            "Unknown number"
        }

    var seconds by remember { mutableIntStateOf(0) }
    var showDialpad by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }

    LaunchedEffect(call) {
        seconds = 0

        while (true) {
            delay(1000)

            if (call?.state == Call.STATE_ACTIVE) {
                seconds++
            }
        }
    }

    val isIncoming = call?.state == Call.STATE_RINGING

    val isEnded = callEnded ||
        call?.state == Call.STATE_DISCONNECTED ||
        call?.state == Call.STATE_DISCONNECTING ||
        call == null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SNSDark)
    ) {
        SNSPhoneCallBackgroundLayerV2()

        when {
            isEnded -> {
                SNSCallEndedScreen(
                    number = number,
                    onCallAgain = {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_DIAL,
                                Uri.parse("tel:$number")
                            )
                        )
                    },
                    onMessage = {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_SENDTO,
                                Uri.parse("smsto:$number")
                            )
                        )
                    },
                    onAddContact = {
                        val intent = Intent(
                            ContactsContract.Intents.Insert.ACTION
                        ).apply {
                            type = ContactsContract.RawContacts.CONTENT_TYPE
                            putExtra(
                                ContactsContract.Intents.Insert.PHONE,
                                number
                            )
                        }
                        context.startActivity(intent)
                    }
                )
            }

            isIncoming -> {
                SNSIncomingScreen(
                    number = number,
                    onAnswer = {
                        call?.let {
                            SNSInCallService.instance?.answer(it)
                        }
                    },
                    onReject = {
                        call?.let {
                            SNSInCallService.instance?.reject(it)
                        }
                    }
                )
            }

            else -> {
                SNSActiveCallScreen(
                    number = number,
                    seconds = seconds,
                    muted = muted,
                    speakerOn = speakerOn,
                    held = held,
                    showDialpad = showDialpad,
                    onMute = {
                        muted = !muted
                        SNSInCallService.instance?.mute(muted)
                    },
                    onSpeaker = {
                        speakerOn = !speakerOn
                        SNSInCallService.instance?.speaker(speakerOn)
                    },
                    onHold = {
                        call?.let {
                            held = !held
                            SNSInCallService.instance?.hold(it)
                        }
                    },
                    onKeypad = {
                        showDialpad = !showDialpad
                    },
                    onEnd = {
                        call?.let {
                            SNSInCallService.instance?.endCall(it)
                        }
                    },
                    onDtmf = { digit ->
                        call?.let {
                            SNSInCallService.instance?.sendDtmf(it, digit)
                            SNSInCallService.instance?.stopDtmf(it)
                        }
                    }
                )
            }
        }

        SNSCallBackgroundSettingsButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 28.dp, end = 16.dp)
        )
    }
}

/* नया नाम: पुराने duplicate function से टकराव नहीं होगा। */
@Composable
private fun SNSPhoneCallBackgroundLayerV2() {
    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    if (!SNSCallBackgroundState.loaded) {
        SNSCallBackgroundState.photoUri.value =
            prefs.getString(SNS_PHOTO_URI, null)

        SNSCallBackgroundState.videoUri.value =
            prefs.getString(SNS_VIDEO_URI, null)

        SNSCallBackgroundState.loaded = true
    }

    val photoUri by SNSCallBackgroundState.photoUri
    val videoUri by SNSCallBackgroundState.videoUri

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF172B4D),
                        Color(0xFF512DA8),
                        Color(0xFF162447)
                    )
                )
            )
    ) {
        if (!videoUri.isNullOrEmpty()) {
            key(videoUri) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(videoUri))
                            setOnPreparedListener { player ->
                                player.isLooping = true
                                start()
                            }
                        }
                    }
                )
            }
        } else if (!photoUri.isNullOrEmpty()) {
            val bitmap = remember(photoUri) {
                runCatching {
                    context.contentResolver.openInputStream(
                        Uri.parse(photoUri)
                    )?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()
            }

            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Call background",
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99081425))
        )
    }
}

@Composable
private fun SNSCallBackgroundSettingsButton(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    var showMenu by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            SNSCallBackgroundState.photoUri.value = uri.toString()
            SNSCallBackgroundState.videoUri.value = null

            prefs.edit()
                .putString(SNS_PHOTO_URI, uri.toString())
                .remove(SNS_VIDEO_URI)
                .apply()
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            SNSCallBackgroundState.videoUri.value = uri.toString()
            SNSCallBackgroundState.photoUri.value = null

            prefs.edit()
                .putString(SNS_VIDEO_URI, uri.toString())
                .remove(SNS_PHOTO_URI)
                .apply()
        }
    }

    Box(modifier = modifier) {
        IconButton(
            onClick = { showMenu = true },
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0xAA26364A))
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = "Call background settings",
                tint = Color.White
            )
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("फोटो लगाएँ") },
                leadingIcon = {
                    Icon(Icons.Default.Image, contentDescription = null)
                },
                onClick = {
                    showMenu = false
                    photoPicker.launch(arrayOf("image/*"))
                }
            )

            DropdownMenuItem(
                text = { Text("वीडियो लगाएँ") },
                leadingIcon = {
                    Icon(Icons.Default.Videocam, contentDescription = null)
                },
                onClick = {
                    showMenu = false
                    videoPicker.launch(arrayOf("video/*"))
                }
            )

            DropdownMenuItem(
                text = { Text("बैकग्राउंड हटाएँ") },
                leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null)
                },
                onClick = {
                    showMenu = false

                    SNSCallBackgroundState.photoUri.value = null
                    SNSCallBackgroundState.videoUri.value = null

                    prefs.edit()
                        .remove(SNS_PHOTO_URI)
                        .remove(SNS_VIDEO_URI)
                        .apply()
                }
            )
        }
    }
}

@Composable
private fun SNSIncomingScreen(
    number: String,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 90.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "INCOMING CALL",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(32.dp))

            Box(
                modifier = Modifier
                    .size(112.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(SNSBlue, SNSPurple)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(65.dp)
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                number,
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                "आपको कॉल आ रही है...",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 16.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CallCircleButton(
                    icon = Icons.Default.CallEnd,
                    color = SNSRed,
                    onClick = onReject
                )
                Spacer(Modifier.height(10.dp))
                Text("Reject", color = Color.White)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CallCircleButton(
                    icon = Icons.Default.Call,
                    color = SNSGreen,
                    onClick = onAnswer
                )
                Spacer(Modifier.height(10.dp))
                Text("Answer", color = Color.White)
            }
        }
    }
}

@Composable
private fun SNSActiveCallScreen(
    number: String,
    seconds: Int,
    muted: Boolean,
    speakerOn: Boolean,
    held: Boolean,
    showDialpad: Boolean,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    onHold: () -> Unit,
    onKeypad: () -> Unit,
    onEnd: () -> Unit,
    onDtmf: (Char) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 82.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (held) "CALL ON HOLD" else "SNS PHONE",
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(25.dp))

        Box(
            modifier = Modifier
                .size(105.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(SNSBlue, SNSPurple)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Person,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(62.dp)
            )
        }

        Spacer(Modifier.height(20.dp))

        Text(
            number,
            color = Color.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            if (held) "On hold"
            else "Connected • ${formatSNSCallTime(seconds)}",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 16.sp
        )

        Spacer(Modifier.height(28.dp))

        if (showDialpad) {
            SNSCallDialpad(onDtmf = onDtmf)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(SNSGlass)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SNSControlButton(
                        icon = if (muted) Icons.Default.MicOff
                        else Icons.Default.Mic,
                        label = if (muted) "Unmute" else "Mute",
                        selected = muted,
                        onClick = onMute
                    )

                    SNSControlButton(
                        icon = Icons.Default.Dialpad,
                        label = "Keypad",
                        onClick = onKeypad
                    )

                    SNSControlButton(
                        icon = Icons.Default.VolumeUp,
                        label = "Speaker",
                        selected = speakerOn,
                        onClick = onSpeaker
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SNSControlButton(
                        icon = Icons.Default.Pause,
                        label = if (held) "Resume" else "Hold",
                        selected = held,
                        onClick = onHold
                    )

                    SNSControlButton(
                        icon = Icons.Default.PersonAdd,
                        label = "Add call",
                        onClick = {}
                    )

                    SNSControlButton(
                        icon = Icons.Default.Bluetooth,
                        label = "Bluetooth",
                        onClick = {}
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        CallCircleButton(
            icon = Icons.Default.CallEnd,
            color = SNSRed,
            onClick = onEnd,
            size = 70.dp
        )
    }
}

@Composable
private fun SNSCallDialpad(
    onDtmf: (Char) -> Unit
) {
    val keys = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9'),
        listOf('*', '0', '#')
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xAA18283D))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        keys.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { digit ->
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color(0x553F6B9A))
                            .clickable { onDtmf(digit) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            digit.toString(),
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SNSCallEndedScreen(
    number: String,
    onCallAgain: () -> Unit,
    onMessage: () -> Unit,
    onAddContact: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(105.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(SNSPurple, SNSBlue)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.CallEnd,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(52.dp)
            )
        }

        Spacer(Modifier.height(24.dp))

        Text(
            "Call Ended",
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        Text(
            number,
            color = Color.White,
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(35.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            SNSControlButton(
                icon = Icons.Default.Call,
                label = "Call",
                onClick = onCallAgain
            )

            SNSControlButton(
                icon = Icons.Default.Message,
                label = "Message",
                onClick = onMessage
            )

            SNSControlButton(
                icon = Icons.Default.PersonAdd,
                label = "Add contact",
                onClick = onAddContact
            )
        }
    }
}

@Composable
private fun SNSControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(82.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    if (selected) SNSBlue
                    else Color(0x663D5B7A)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(25.dp)
            )
        }

        Spacer(Modifier.height(7.dp))

        Text(
            label,
            color = Color.White,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CallCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 66.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.43f)
        )
    }
}

private fun formatSNSCallTime(seconds: Int): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60

    return "%02d:%02d".format(minutes, remainingSeconds)
}






