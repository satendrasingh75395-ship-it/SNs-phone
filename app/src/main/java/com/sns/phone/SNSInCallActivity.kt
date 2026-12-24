
package com.sns.phone

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val SNS_BG_PREF = "sns_call_background"
private const val SNS_PHOTO_URI = "photo_uri"
private const val SNS_VIDEO_URI = "video_uri"

private object SNSCallBackgroundState {
    val photoUri = mutableStateOf<String?>(null)
    val videoUri = mutableStateOf<String?>(null)
    var loaded = false
}

private val SNSBlue = Color(0xFF75B9F4)
private val SNSPurple = Color(0xFF9B78E8)
private val SNSGreen = Color(0xFF20B875)
private val SNSRed = Color(0xFFE53935)
private val SNSGlass = Color(0x553D315D)

// --------------------------------------------------
// MAIN ACTIVITY
// --------------------------------------------------

class SNSInCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        val showDialpad = intent.getBooleanExtra(
            "SHOW_DIALPAD", false
        )

        setContent {
            MaterialTheme {
                SNSCallScreen(showDialpad)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

// --------------------------------------------------
// MAIN CALL SCREEN
// --------------------------------------------------

@Composable
fun SNSCallScreen(
    showDialpadInitially: Boolean = false
) {
    val context = LocalContext.current

    val call by SNSActiveCall.currentCall
    val state by SNSActiveCall.callState
    val ended by SNSActiveCall.callEnded
    val number by SNSActiveCall.lastNumber
    val muted by SNSActiveCall.muted
    val speaker by SNSActiveCall.isSpeakerOn

    var showDialpad by remember {
        mutableStateOf(showDialpadInitially)
    }

    var seconds by remember {
        mutableIntStateOf(0)
    }

    val service = SNSInCallService.instance

    val contact = remember(number) {
        getSNSContactInfo(context, number)
    }

    LaunchedEffect(state) {
        if (
            state == Call.STATE_ACTIVE ||
            state == Call.STATE_HOLDING
        ) {
            while (true) {
                delay(1000)
                seconds++
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {

        // Photo / Video / Colorful Background
        SNSCallBackgroundLayer()

        when {

            // INCOMING CALL
            state == Call.STATE_RINGING -> {

                SNSIncomingScreen(
                    name = contact.first,
                    number = number,
                    photo = contact.second,

                    onAnswer = {
                        call?.let {
                            service?.answer(it)
                        }
                    },

                    onReject = {
                        call?.let {
                            service?.reject(it)
                        }
                    }
                )
            }

            // CALL ENDED
            ended || state == Call.STATE_DISCONNECTED -> {

                SNSCallEndedScreen(
                    name = contact.first,
                    number = number,

                    onCallAgain = {
                        val intent = Intent(
                            Intent.ACTION_DIAL,
                            Uri.parse("tel:$number")
                        )
                        context.startActivity(intent)
                    }
                )
            }

            // OUTGOING / ACTIVE CALL
            call != null -> {

                SNSActiveCallScreen(
                    name = contact.first,
                    number = number,
                    photo = contact.second,
                    state = state,
                    seconds = seconds,
                    muted = muted,
                    speaker = speaker,
                    showDialpad = showDialpad,

                    onMute = {
                        service?.mute(!muted)
                    },

                    onSpeaker = {
                        service?.speaker(!speaker)
                    },

                    onHold = {
                        call?.let {
                            service?.hold(it)
                        }
                    },

                    onEnd = {
                        call?.let {
                            service?.endCall(it)
                        }
                    },

                    onDialpad = {
                        showDialpad = !showDialpad
                    },

                    onAddCall = {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL)
                        )
                    },

                    onDtmf = { digit ->
                        call?.let {
                            service?.sendDtmf(it, digit)
                        }
                    },

                    onStopDtmf = {
                        call?.let {
                            service?.stopDtmf(it)
                        }
                    }
                )
            }

            else -> {
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Waiting for call...",
                        color = Color.White,
                        fontSize = 20.sp
                    )
                }
            }
        }

        // BACKGROUND SETTINGS BUTTON
        SNSCallBackgroundSettingsButton()
    }
}

// --------------------------------------------------
// BACKGROUND LAYER
// --------------------------------------------------

@Composable
private fun SNSCallBackgroundLayer() {

    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    val photoUri by SNSCallBackgroundState.photoUri
    val videoUri by SNSCallBackgroundState.videoUri

    LaunchedEffect(Unit) {
        if (!SNSCallBackgroundState.loaded) {

            SNSCallBackgroundState.photoUri.value =
                prefs.getString(SNS_PHOTO_URI, null)

            SNSCallBackgroundState.videoUri.value =
                prefs.getString(SNS_VIDEO_URI, null)

            SNSCallBackgroundState.loaded = true
        }
    }

    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = photoUri
    ) {
        value = withContext(Dispatchers.IO) {
            try {
                photoUri?.let {
                    context.contentResolver
                        .openInputStream(Uri.parse(it))
                        ?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF183B65),
                        Color(0xFF7653A9),
                        Color(0xFFB45B91),
                        Color(0xFF253B62)
                    )
                )
            )
    ) {

        if (!videoUri.isNullOrBlank()) {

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

        } else if (bitmap != null) {

            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Call background",
                modifier = Modifier.fillMaxSize()
            )
        }

        // Transparent dark layer for readable buttons
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x33000000),
                            Color(0x11000000),
                            Color(0x55000000)
                        )
                    )
                )
        )
    }
}

// --------------------------------------------------
// BACKGROUND SETTINGS
// --------------------------------------------------

@Composable
private fun SNSCallBackgroundSettingsButton() {

    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    var showSettings by remember {
        mutableStateOf(false)
    }

    val photoPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->

            if (uri != null) {

                try {
                    context.contentResolver
                        .takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                } catch (_: Exception) {
                }

                prefs.edit()
                    .putString(SNS_PHOTO_URI, uri.toString())
                    .remove(SNS_VIDEO_URI)
                    .apply()

                SNSCallBackgroundState.photoUri.value =
                    uri.toString()

                SNSCallBackgroundState.videoUri.value = null
            }
        }

    val videoPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->

            if (uri != null) {

                try {
                    context.contentResolver
                        .takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                } catch (_: Exception) {
                }

                prefs.edit()
                    .putString(SNS_VIDEO_URI, uri.toString())
                    .remove(SNS_PHOTO_URI)
                    .apply()

                SNSCallBackgroundState.videoUri.value =
                    uri.toString()

                SNSCallBackgroundState.photoUri.value = null
            }
        }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopEnd
    ) {

        IconButton(
            onClick = {
                showSettings = true
            },
            modifier = Modifier.padding(8.dp)
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = "Call Background Settings",
                tint = Color.White,
                modifier = Modifier.size(27.dp)
            )
        }
    }

    if (showSettings) {

        AlertDialog(
            onDismissRequest = {
                showSettings = false
            },

            title = {
                Text("Call Screen Settings")
            },

            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp)
                ) {

                    Text("Choose call screen background")

                    Button(
                        onClick = {
                            showSettings = false
                            photoPicker.launch(
                                arrayOf("image/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Choose Photo")
                    }

                    Button(
                        onClick = {
                            showSettings = false
                            videoPicker.launch(
                                arrayOf("video/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Choose Video")
                    }

                    OutlinedButton(
                        onClick = {

                            prefs.edit()
                                .remove(SNS_PHOTO_URI)
                                .remove(SNS_VIDEO_URI)
                                .apply()

                            SNSCallBackgroundState.photoUri.value = null
                            SNSCallBackgroundState.videoUri.value = null

                            showSettings = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Background")
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        showSettings = false
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }
}

// --------------------------------------------------
// CONTACT INFORMATION
// --------------------------------------------------

private fun getSNSContactInfo(
    context: Context,
    number: String
): Pair<String, Bitmap?> {

    if (number.isBlank()) {
        return Pair("Unknown", null)
    }

    return try {

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )

        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.PHOTO_URI
            ),
            null,
            null,
            null
        )?.use { cursor ->

            if (cursor.moveToFirst()) {

                val name = cursor.getString(0) ?: number
                val photoUri = cursor.getString(1)

                val bitmap = photoUri?.let {
                    context.contentResolver
                        .openInputStream(Uri.parse(it))
                        ?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                }

                return Pair(name, bitmap)
            }
        }

        Pair(number, null)

    } catch (_: Exception) {
        Pair(number, null)
    }
}

// --------------------------------------------------
// CONTACT PHOTO
// --------------------------------------------------

@Composable
private fun SNSContactPhoto(
    name: String,
    photo: Bitmap?,
    size: Int
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(SNSBlue, SNSPurple)
                )
            ),
        contentAlignment = Alignment.Center
    ) {

        if (photo != null) {

            Image(
                bitmap = photo.asImageBitmap(),
                contentDescription = "Contact photo",
                modifier = Modifier.fillMaxSize()
            )

        } else {

            Text(
                name.firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                fontSize = (size / 2).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// --------------------------------------------------
// INCOMING CALL SCREEN
// --------------------------------------------------

@Composable
private fun SNSIncomingScreen(
    name: String,
    number: String,
    photo: Bitmap?,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 24.dp,
                end = 24.dp,
                top = 65.dp,
                bottom = 25.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            "Incoming call",
            color = Color.White,
            fontSize = 15.sp
        )

        Spacer(Modifier.height(38.dp))

        Text(
            name,
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            number,
            color = Color.White,
            fontSize = 16.sp
        )

        Spacer(Modifier.height(28.dp))

        SNSContactPhoto(
            name = name,
            photo = photo,
            size = 115
        )

        Spacer(Modifier.weight(1f))

        Text(
            "Incoming call",
            color = Color.White,
            fontSize = 16.sp
        )

        Spacer(Modifier.height(42.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {

            SNSRoundButton(
                Icons.Default.Call,
                "Answer",
                SNSGreen,
                onAnswer
            )

            SNSRoundButton(
                Icons.Default.CallEnd,
                "Decline",
                SNSRed,
                onReject
            )
        }

        Spacer(Modifier.height(35.dp))
    }
}

// --------------------------------------------------
// ACTIVE / OUTGOING CALL SCREEN
// --------------------------------------------------

@Composable
private fun SNSActiveCallScreen(
    name: String,
    number: String,
    photo: Bitmap?,
    state: Int,
    seconds: Int,
    muted: Boolean,
    speaker: Boolean,
    showDialpad: Boolean,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    onHold: () -> Unit,
    onEnd: () -> Unit,
    onDialpad: () -> Unit,
    onAddCall: () -> Unit,
    onDtmf: (Char) -> Unit,
    onStopDtmf: () -> Unit
) {

    val status = when (state) {
        Call.STATE_DIALING -> "Calling..."
        Call.STATE_CONNECTING -> "Connecting..."
        Call.STATE_HOLDING -> "On hold"
        Call.STATE_ACTIVE -> "Connected"
        else -> "Call in progress"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 22.dp,
                vertical = 28.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Spacer(Modifier.height(35.dp))

        SNSContactPhoto(
            name = name,
            photo = photo,
            size = 105
        )

        Spacer(Modifier.height(20.dp))

        Text(
            name,
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            number,
            color = Color.White,
            fontSize = 17.sp
        )

        Spacer(Modifier.height(12.dp))

        Text(
            if (
                state == Call.STATE_ACTIVE ||
                state == Call.STATE_HOLDING
            ) formatSNSCallTime(seconds) else status,
            color = Color.White,
            fontSize = 17.sp
        )

        Spacer(Modifier.weight(1f))

        if (showDialpad) {

            SNSDialpad(
                onDigit = onDtmf,
                onClose = onDialpad
            )

        } else {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(SNSGlass)
                    .padding(
                        horizontal = 12.dp,
                        vertical = 20.dp
                    )
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {

                    SNSControl(
                        Icons.Default.Add,
                        "Add call",
                        onAddCall
                    )

                    SNSControl(
                        Icons.Default.Pause,
                        "Hold",
                        onHold,
                        state == Call.STATE_HOLDING
                    )

                    SNSControl(
                        Icons.Default.Bluetooth,
                        "Bluetooth",
                        {}
                    )
                }

                Spacer(Modifier.height(25.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {

                    SNSControl(
                        Icons.Default.VolumeUp,
                        "Speaker",
                        onSpeaker,
                        speaker
                    )

                    SNSControl(
                        Icons.Default.MicOff,
                        "Mute",
                        onMute,
                        muted
                    )

                    SNSControl(
                        Icons.Default.Dialpad,
                        "Keypad",
                        onDialpad
                    )
                }

                Spacer(Modifier.height(25.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {

                    SNSRoundButton(
                        Icons.Default.CallEnd,
                        "End",
                        SNSRed,
                        onEnd
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

// --------------------------------------------------
// CALL CONTROL BUTTON
// --------------------------------------------------

@Composable
private fun SNSControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false
) {

    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    if (selected) Color.White
                    else Color(0x664C3B69)
                )
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {

            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) SNSPurple else Color.White,
                modifier = Modifier.size(29.dp)
            )
        }

        Spacer(Modifier.height(7.dp))

        Text(
            label,
            color = Color.White,
            fontSize = 12.sp
        )
    }
}

// --------------------------------------------------
// ROUND BUTTON
// --------------------------------------------------

@Composable
private fun SNSRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {

    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Box(
            modifier = Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(color)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {

            Icon(
                icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            label,
            color = Color.White,
            fontSize = 14.sp
        )
    }
}

// --------------------------------------------------
// IN-CALL DIALPAD
// --------------------------------------------------

@Composable
private fun SNSDialpad(
    onDigit: (Char) -> Unit,
    onClose: () -> Unit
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
            .clip(RoundedCornerShape(25.dp))
            .background(Color(0xCC493D70))
            .padding(15.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        keys.forEach { row ->

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {

                row.forEach { digit ->

                    TextButton(
                        onClick = {
                            onDigit(digit)
                        },
                        modifier = Modifier.size(65.dp)
                    ) {

                        Text(
                            digit.toString(),
                            color = Color.White,
                            fontSize = 25.sp
                        )
                    }
                }
            }
        }

        TextButton(onClick = onClose) {
            Text(
                "Close keypad",
                color = Color.White
            )
        }
    }
}

// --------------------------------------------------
// CALL ENDED SCREEN
// --------------------------------------------------

@Composable
private fun SNSCallEndedScreen(
    name: String,
    number: String,
    onCallAgain: () -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Icon(
            Icons.Default.CallEnd,
            contentDescription = null,
            tint = SNSRed,
            modifier = Modifier.size(65.dp)
        )

        Spacer(Modifier.height(20.dp))

        Text(
            "Call ended",
            color = Color.White,
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        Text(
            name,
            color = Color.White,
            fontSize = 20.sp
        )

        Text(
            number,
            color = Color.White
        )

        Spacer(Modifier.height(35.dp))

        SNSRoundButton(
            Icons.Default.Call,
            "Call again",
            SNSGreen,
            onCallAgain
        )
    }
}

// --------------------------------------------------
// CALL TIMER
// --------------------------------------------------

private fun formatSNSCallTime(seconds: Int): String {

    val minutes = seconds / 60
    val remaining = seconds % 60

    return "%02d:%02d".format(minutes, remaining)
}





