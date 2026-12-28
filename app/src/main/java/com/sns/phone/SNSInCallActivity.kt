package com.sns.phone

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.Call
import android.telecom.VideoProfile
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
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
private val SNSGreen = Color(0xFF16A36A)
private val SNSRed = Color(0xFFE53935)

private object SNSCallBackgroundState {
    val photoUri = mutableStateOf<String?>(null)
    val videoUri = mutableStateOf<String?>(null)
    var loaded = false
}

private object SNSCallUiStyleState {
    val outlineColor = mutableStateOf(Color.White)
    val iconColor = mutableStateOf(Color.White)
    val outlineWidth = mutableFloatStateOf(1.5f)
    val buttonShape = mutableStateOf("गोल")
    val backgroundPreset = mutableStateOf("Black")
    val incomingAnswerStyle = mutableIntStateOf(1)
    val loaded = mutableStateOf(false)
}

private fun loadSNSCallUiStyle(context: Context) {
    if (SNSCallUiStyleState.loaded.value) return

    val prefs = context.getSharedPreferences(
        SNS_BG_PREF,
        Context.MODE_PRIVATE
    )

    SNSCallUiStyleState.outlineColor.value =
        Color(
            prefs.getLong(
                "control_outline_color",
                android.graphics.Color.WHITE.toLong()
            ).toULong()
        )

    SNSCallUiStyleState.iconColor.value =
        Color(
            prefs.getLong(
                "control_icon_color",
                android.graphics.Color.WHITE.toLong()
            ).toULong()
        )

    SNSCallUiStyleState.outlineWidth.floatValue =
        prefs.getFloat("control_outline_width", 1.5f).coerceIn(0.5f, 4f)

    SNSCallUiStyleState.buttonShape.value =
        prefs.getString("control_button_shape", "गोल") ?: "गोल"

    SNSCallUiStyleState.backgroundPreset.value =
        prefs.getString("call_background_preset", "Black") ?: "Black"

    SNSCallUiStyleState.incomingAnswerStyle.intValue =
        prefs.getInt("incoming_answer_style", 1).coerceIn(1, 4)

    SNSCallUiStyleState.loaded.value = true
}

private fun saveSNSCallUiStyle(context: Context) {
    context.getSharedPreferences(
        SNS_BG_PREF,
        Context.MODE_PRIVATE
    ).edit()
        .putLong(
            "control_outline_color",
            SNSCallUiStyleState.outlineColor.value.value.toLong()
        )
        .putLong(
            "control_icon_color",
            SNSCallUiStyleState.iconColor.value.value.toLong()
        )
        .putFloat(
            "control_outline_width",
            SNSCallUiStyleState.outlineWidth.floatValue
        )
        .putString(
            "control_button_shape",
            SNSCallUiStyleState.buttonShape.value
        )
        .putString(
            "call_background_preset",
            SNSCallUiStyleState.backgroundPreset.value
        )
        .putInt(
            "incoming_answer_style",
            SNSCallUiStyleState.incomingAnswerStyle.intValue
        )
        .apply()
}

private data class SNSCallerInfo(
    val displayName: String,
    val photoUri: String?
)

class SNSInCallActivity : ComponentActivity() {

    private var proximityWakeLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // हर नई Incoming Call पर चुना हुआ डिज़ाइन दोबारा लोड करें।
        SNSCallUiStyleState.loaded.value = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        val powerManager =
            getSystemService(Context.POWER_SERVICE) as? PowerManager

        if (
            powerManager?.isWakeLockLevelSupported(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK
            ) == true
        ) {
            proximityWakeLock = powerManager.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                "SNSPhone::ProximityScreenOff"
            )
        }

        setContent {
            MaterialTheme {
                SNSCallScreen(
                    onUpdateProximity = { shouldEnable ->
                        setProximityLock(shouldEnable)
                    },
                    onFinish = {
                        setProximityLock(false)

                        if (SNSActiveCall.isIncomingCall.value) {
                            runCatching {
                                startActivity(
                                    Intent(Intent.ACTION_MAIN)
                                        .addCategory(Intent.CATEGORY_HOME)
                                )
                            }
                        }

                        finish()
                    }
                )
            }
        }
    }

    private fun setProximityLock(enable: Boolean) {
        val wakeLock = proximityWakeLock ?: return

        runCatching {
            if (enable) {
                if (!wakeLock.isHeld) {
                    wakeLock.acquire(60 * 60 * 1000L)
                }
            } else {
                if (wakeLock.isHeld) {
                    wakeLock.release(
                        PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        setProximityLock(false)
        super.onDestroy()
    }
}

@Composable
private fun SNSCallScreen(
    onUpdateProximity: (Boolean) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        loadSNSCallUiStyle(context)
    }

    var showCallCustomize by remember { mutableStateOf(false) }

        val call by SNSActiveCall.currentCall
    val callEnded by SNSActiveCall.callEnded
    val callState by SNSActiveCall.callState


    val number = call?.details?.handle?.schemeSpecificPart
        ?: SNSActiveCall.lastNumber.value.ifBlank {
            "Unknown number"
        }

    val callerInfo = remember(number) {
        lookupSNSCaller(context, number)
    }

    val displayName = callerInfo.displayName

    var seconds by remember { mutableIntStateOf(0) }
    var showDialpad by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var recordingNotice by remember { mutableStateOf(false) }

        val isIncoming = callState == Call.STATE_RINGING

    val isEnded =
        callEnded ||
        callState == Call.STATE_DISCONNECTED ||
        callState == Call.STATE_DISCONNECTING ||
        call == null
    
           LaunchedEffect(isIncoming, isEnded, speakerOn, showDialpad) {
        val enableSensor =
            !isIncoming && !isEnded && !speakerOn && !showDialpad

        onUpdateProximity(enableSensor)
    }

    LaunchedEffect(call, callState) {
        if (callState == Call.STATE_ACTIVE) {
            while (SNSActiveCall.callState.intValue == Call.STATE_ACTIVE) {
                delay(1000)
                seconds++
            }
        } else if (callState == Call.STATE_RINGING || callState == Call.STATE_DIALING) {
            seconds = 0
        }
    }

    LaunchedEffect(isEnded) {
        if (isEnded) {
            delay(4500)
            onFinish()
        }
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        SNSPhoneCallBackgroundLayer()

        when {
            isEnded -> SNSCallEndedScreen(
                displayName = displayName,
                number = number,
                photoUri = callerInfo.photoUri,
                onCallAgain = {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_DIAL,
                            Uri.parse("tel:${Uri.encode(number)}")
                        )
                    )
                    onFinish()
                },
                onMessage = {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_SENDTO,
                            Uri.parse("smsto:${Uri.encode(number)}")
                        )
                    )
                    onFinish()
                },
                onAddContact = {
                    val intent =
                        Intent(ContactsContract.Intents.Insert.ACTION).apply {
                            type = ContactsContract.RawContacts.CONTENT_TYPE
                            putExtra(
                                ContactsContract.Intents.Insert.PHONE,
                                number
                            )
                        }

                    context.startActivity(intent)
                    onFinish()
                },
                onAddTag = {
                    Toast.makeText(
                        context,
                        "Add Tag सुविधा Contacts/Call details में उपलब्ध होगी।",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onBlock = {
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val telecomManager =
                                context.getSystemService(
                                    Context.TELECOM_SERVICE
                                ) as? android.telecom.TelecomManager

                            val intent =
                                telecomManager?.createManageBlockedNumbersIntent()

                            if (intent != null) {
                                context.startActivity(intent)
                            } else {
                                Toast.makeText(
                                    context,
                                    "Blocked Numbers उपलब्ध नहीं हैं।",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            Toast.makeText(
                                context,
                                "इस Android वर्जन में Block Numbers सेटिंग उपलब्ध नहीं है।",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(
                            context,
                            "Blocked Numbers नहीं खुल सके।",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )

            isIncoming -> SNSIncomingScreen(
                displayName = displayName,
                number = number,
                photoUri = callerInfo.photoUri,
                answerStyle =
                    SNSCallUiStyleState.incomingAnswerStyle.intValue,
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

            else -> SNSActiveCallScreen(
                displayName = displayName,
                number = number,
                photoUri = callerInfo.photoUri,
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
                },
                onAddCall = {
                    context.startActivity(Intent(Intent.ACTION_DIAL))
                },
                onBluetooth = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                        )
                    }
                },
                onVideo = {
                    call?.let { activeCall ->
                        runCatching {
                            activeCall.videoCall?.sendSessionModifyRequest(
                                VideoProfile(VideoProfile.STATE_BIDIRECTIONAL)
                            )
                        }.onFailure {
                            Toast.makeText(
                                context,
                                "Video call इस नेटवर्क/डिवाइस पर उपलब्ध नहीं है।",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onNotes = {
                    showNotes = true
                },
                onRecording = {
                    recordingNotice = true
                }
            )
        }

        SNSCallOverflowMenu(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 28.dp, end = 16.dp),
            onCustomize = {
                showCallCustomize = true
            }
        )
    }

    if (showCallCustomize) {
        SNSCallCustomizeDialog(
            onDismiss = {
                showCallCustomize = false
            }
        )
    }

    if (showNotes) {
        AlertDialog(
            onDismissRequest = {
                showNotes = false
            },
            title = {
                Text("Call Notes")
            },
            text = {
                OutlinedTextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    placeholder = {
                        Text("इस कॉल के नोट्स लिखें")
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotes = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotes = false
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }

    if (recordingNotice) {
        AlertDialog(
            onDismissRequest = {
                recordingNotice = false
            },
            title = {
                Text("Call Recording")
            },
            text = {
                Text(
                    "इस स्क्रीन का Recording बटन अभी केवल स्थिति दिखाता है। " +
                        "Android और डिवाइस की अनुमति के बिना कॉल ऑडियो रिकॉर्डिंग शुरू नहीं की जाती।"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        recordingNotice = false
                    }
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun SNSCallCustomizeDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    loadSNSCallUiStyle(context)

    val outlineColors = listOf(
        "सफेद" to Color.White,
        "काला" to Color.Black,
        "नीला" to Color(0xFF2196F3),
        "हरा" to Color(0xFF16A36A),
        "बैंगनी" to Color(0xFFB388FF),
        "लाल" to Color(0xFFE53935)
    )

    val iconColors = listOf(
        "सफेद" to Color.White,
        "काला" to Color.Black,
        "नीला" to Color(0xFF64B5F6),
        "पीला" to Color(0xFFFFD54F)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Call Screen Customize")
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Incoming Call: Answer / Reject Design",
                    fontWeight = FontWeight.Bold
                )

                Text("आने वाली कॉल पर दिखने वाला डिज़ाइन चुनें")

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        1 to "1. Side Swipe (झिलमिल एरो)",
                        2 to "2. Single Button Vertical Swipe",
                        3 to "3. Center Horizontal Swipe",
                        4 to "4. Answer / Reject Buttons"
                    ).forEach { (style, label) ->
                        FilterChip(
                            selected =
                                SNSCallUiStyleState.incomingAnswerStyle.intValue == style,
                            onClick = {
                                SNSCallUiStyleState.incomingAnswerStyle.intValue =
                                    style
                                saveSNSCallUiStyle(context)
                            },
                            label = {
                                Text(label)
                            }
                        )
                    }
                }

                HorizontalDivider()

                Text("कॉल स्क्रीन बैकग्राउंड")

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(
                        "Black",
                        "Blue",
                        "Green",
                        "Purple",
                        "Default"
                    ).chunked(2).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { preset ->
                                FilterChip(
                                    selected =
                                        SNSCallUiStyleState.backgroundPreset.value == preset,
                                    onClick = {
                                        SNSCallUiStyleState.backgroundPreset.value =
                                            preset

                                        SNSCallBackgroundState.photoUri.value = null
                                        SNSCallBackgroundState.videoUri.value = null

                                        context.getSharedPreferences(
                                            SNS_BG_PREF,
                                            Context.MODE_PRIVATE
                                        ).edit()
                                            .remove(SNS_PHOTO_URI)
                                            .remove(SNS_VIDEO_URI)
                                            .apply()

                                        saveSNSCallUiStyle(context)
                                    },
                                    label = {
                                        Text(preset)
                                    }
                                )
                            }
                        }
                    }
                }

                Text("बॉर्डर का रंग")

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    outlineColors.chunked(3).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { (name, color) ->
                                FilterChip(
                                    selected =
                                        SNSCallUiStyleState.outlineColor.value == color,
                                    onClick = {
                                        SNSCallUiStyleState.outlineColor.value =
                                            color
                                        saveSNSCallUiStyle(context)
                                    },
                                    label = {
                                        Text(name)
                                    }
                                )
                            }
                        }
                    }
                }

                Text("सिंबल का रंग")

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    iconColors.forEach { (name, color) ->
                        FilterChip(
                            selected =
                                SNSCallUiStyleState.iconColor.value == color,
                            onClick = {
                                SNSCallUiStyleState.iconColor.value = color
                                saveSNSCallUiStyle(context)
                            },
                            label = {
                                Text(name)
                            }
                        )
                    }
                }

                Text(
                    "बॉर्डर की मोटाई: ${
                        "%.1f".format(
                            SNSCallUiStyleState.outlineWidth.floatValue
                        )
                    }"
                )

                Slider(
                    value = SNSCallUiStyleState.outlineWidth.floatValue,
                    onValueChange = {
                        SNSCallUiStyleState.outlineWidth.floatValue = it
                        saveSNSCallUiStyle(context)
                    },
                    valueRange = 0.5f..4f
                )

                Text("बटन का आकार")

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected =
                            SNSCallUiStyleState.buttonShape.value == "गोल",
                        onClick = {
                            SNSCallUiStyleState.buttonShape.value = "गोल"
                            saveSNSCallUiStyle(context)
                        },
                        label = {
                            Text("गोल")
                        }
                    )

                    FilterChip(
                        selected =
                            SNSCallUiStyleState.buttonShape.value == "चौकोर",
                        onClick = {
                            SNSCallUiStyleState.buttonShape.value = "चौकोर"
                            saveSNSCallUiStyle(context)
                        },
                        label = {
                            Text("चौकोर")
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("हो गया")
            }
        }
    )
}

private fun lookupSNSCaller(
    context: Context,
    number: String
): SNSCallerInfo {

    if (number.isBlank() || number == "Unknown number") {
        return SNSCallerInfo(
            number.ifBlank { "Unknown number" },
            null
        )
    }

    return runCatching {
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
                val name = cursor.getString(0).orEmpty()
                val photo = cursor.getString(1)

                if (name.isNotBlank()) {
                    SNSCallerInfo(name, photo)
                } else {
                    SNSCallerInfo(number, photo)
                }
            } else {
                SNSCallerInfo(number, null)
            }
        } ?: SNSCallerInfo(number, null)

    }.getOrDefault(
        SNSCallerInfo(number, null)
    )
}

@Composable
private fun SNSCallerAvatar(
    displayName: String,
    photoUri: String?,
    size: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current

    val bitmap = remember(photoUri) {
        if (photoUri.isNullOrBlank()) {
            null
        } else {
            runCatching {
                context.contentResolver.openInputStream(
                    Uri.parse(photoUri)
                )?.use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF1F2937))
            .border(
                2.dp,
                Color.White.copy(alpha = 0.25f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Contact photo",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Default.Person,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.58f)
            )
        }
    }
}

@Composable
private fun SNSPhoneCallBackgroundLayer() {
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

    val bgBrush = when (
        SNSCallUiStyleState.backgroundPreset.value
    ) {
        "Blue" -> Brush.verticalGradient(
            listOf(
                Color(0xFF071D49),
                Color(0xFF1565C0),
                Color(0xFF08152E)
            )
        )

        "Green" -> Brush.verticalGradient(
            listOf(
                Color(0xFF063B2B),
                Color(0xFF159B68),
                Color(0xFF08251D)
            )
        )

        "Purple" -> Brush.verticalGradient(
            listOf(
                Color(0xFF261044),
                Color(0xFF7655C8),
                Color(0xFF160D2B)
            )
        )

        else -> Brush.verticalGradient(
            listOf(Color.Black, Color.Black)
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(bgBrush)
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

            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
            )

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

                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0x88000000))
                )
            }
        }
    }
}

@Composable
private fun SNSCallOverflowMenu(
    modifier: Modifier = Modifier,
    onCustomize: () -> Unit
) {
    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    var expanded by remember {
        mutableStateOf(false)
    }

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

    Box(modifier) {

        IconButton(
            onClick = {
                expanded = true
            },
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0xAA22222C))
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = "More options",
                tint = Color.White
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
            }
        ) {

            DropdownMenuItem(
                text = {
                    Text("Customize Call Screen")
                },
                leadingIcon = {
                    Icon(Icons.Default.Tune, null)
                },
                onClick = {
                    expanded = false
                    onCustomize()
                }
            )

            DropdownMenuItem(
                text = {
                    Text("फोटो लगाएँ")
                },
                leadingIcon = {
                    Icon(Icons.Default.Image, null)
                },
                onClick = {
                    expanded = false
                    photoPicker.launch(arrayOf("image/*"))
                }
            )

            DropdownMenuItem(
                text = {
                    Text("वीडियो लगाएँ")
                },
                leadingIcon = {
                    Icon(Icons.Default.Videocam, null)
                },
                onClick = {
                    expanded = false
                    videoPicker.launch(arrayOf("video/*"))
                }
            )

            DropdownMenuItem(
                text = {
                    Text("बैकग्राउंड हटाएँ")
                },
                leadingIcon = {
                    Icon(Icons.Default.Delete, null)
                },
                onClick = {
                    expanded = false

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
private fun ShimmerArrows(
    isRight: Boolean,
    color: Color
) {
    val infiniteTransition =
        rememberInfiniteTransition(label = "arrows")

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            val idx = if (isRight) i else (2 - i)
            val dist = kotlin.math.abs(phase - idx)
            val alpha =
                (1f - (dist * 0.55f)).coerceIn(0.2f, 1f)

            Icon(
                imageVector = if (isRight) {
                    Icons.Default.ChevronRight
                } else {
                    Icons.Default.ChevronLeft
                },
                contentDescription = null,
                tint = color,
                modifier = Modifier
                    .size(26.dp)
                    .alpha(alpha)
            )
        }
    }
}

@Composable
private fun SNSIncomingScreen(
    displayName: String,
    number: String,
    photoUri: String?,
    answerStyle: Int,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    var dragX by remember {
        mutableFloatStateOf(0f)
    }

    var dragY by remember {
        mutableFloatStateOf(0f)
    }

    val gestureModifier = Modifier.pointerInput(answerStyle) {
        detectDragGestures(
            onDragEnd = {
                when (answerStyle) {
                    1, 3 -> {
                        if (dragX > 90f) {
                            onAnswer()
                        } else if (dragX < -90f) {
                            onReject()
                        }
                    }

                    2 -> {
                        if (dragY < -90f) {
                            onAnswer()
                        } else if (dragY > 90f) {
                            onReject()
                        }
                    }
                }

                dragX = 0f
                dragY = 0f
            },

            onDragCancel = {
                dragX = 0f
                dragY = 0f
            },

            onDrag = { change, amount ->
                change.consume()
                dragX += amount.x
                dragY += amount.y
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (answerStyle == 4) {
                    Modifier
                } else {
                    gestureModifier
                }
            )
            .background(Color.Black)
            .padding(
                horizontal = 24.dp,
                vertical = 58.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Incoming call",
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(18.dp))

            SNSCallerAvatar(
                displayName,
                photoUri,
                116.dp
            )

            Spacer(Modifier.height(18.dp))

            Text(
                displayName,
                color = Color.White,
                fontSize = 29.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            if (displayName != number) {
                Spacer(Modifier.height(5.dp))

                Text(
                    number,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 17.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                "आपको कॉल आ रही है...",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 15.sp
            )
        }

        when (answerStyle) {

            1 -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                onAnswer()
                            }
                        ) {
                            Box(
                                Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(SNSGreen),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Call,
                                    "Answer",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(Modifier.width(4.dp))

                            ShimmerArrows(
                                isRight = true,
                                color = Color(0xFF00E676)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                onReject()
                            }
                        ) {
                            ShimmerArrows(
                                isRight = false,
                                color = Color(0xFFFF5252)
                            )

                            Spacer(Modifier.width(4.dp))

                            Box(
                                Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(SNSRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.CallEnd,
                                    "Reject",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        "दाएँ स्वाइप = Answer  •  बाएँ स्वाइप = Reject",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            2 -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowUp,
                        null,
                        tint = Color(0xFF00E676),
                        modifier = Modifier.size(56.dp)
                    )

                    Text(
                        "ऊपर स्वाइप करें — Answer",
                        color = Color(0xFF00E676),
                        fontWeight = FontWeight.Bold
                    )

                    Box(
                        Modifier
                            .size(108.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF222222))
                            .border(
                                2.dp,
                                Color.White.copy(alpha = 0.7f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Call,
                            null,
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    Text(
                        "नीचे स्वाइप करें — Reject",
                        color = Color(0xFFFF5252),
                        fontWeight = FontWeight.Bold
                    )

                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        null,
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(56.dp)
                    )
                }
            }

            3 -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.ArrowBack,
                            null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(40.dp)
                        )

                        Box(
                            Modifier
                                .size(100.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF222222))
                                .border(
                                    2.dp,
                                    Color.White.copy(alpha = 0.7f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Call,
                                null,
                                tint = Color.White,
                                modifier = Modifier.size(46.dp)
                            )
                        }

                        Icon(
                            Icons.Default.ArrowForward,
                            null,
                            tint = Color(0xFF00E676),
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        "दाएँ स्वाइप = Answer • बाएँ स्वाइप = Reject",
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    IncomingWideButton(
                        icon = Icons.Default.Call,
                        label = "Answer",
                        color = Color(0xFF00C853),
                        modifier = Modifier.weight(1f),
                        onClick = onAnswer
                    )

                    IncomingWideButton(
                        icon = Icons.Default.CallEnd,
                        label = "Reject",
                        color = Color(0xFFE53935),
                        modifier = Modifier.weight(1f),
                        onClick = onReject
                    )
                }
            }
        }
    }
}

@Composable
private fun IncomingWideButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(132.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(color)
            .clickable {
                onClick()
            }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(38.dp)
        )

        Spacer(Modifier.height(8.dp))

        Text(
            label,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SNSActiveCallScreen(
    displayName: String,
    number: String,
    photoUri: String?,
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
    onDtmf: (Char) -> Unit,
    onAddCall: () -> Unit,
    onBluetooth: () -> Unit,
    onVideo: () -> Unit,
    onNotes: () -> Unit,
    onRecording: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 20.dp,
                vertical = 76.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (held) "On hold" else "Call in progress",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 16.sp
        )

        Spacer(Modifier.height(28.dp))

        SNSCallerAvatar(
            displayName,
            photoUri,
            94.dp
        )

        Spacer(Modifier.height(18.dp))

        Text(
            displayName,
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        if (displayName != number) {
            Text(
                number,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 15.sp
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            if (held) "Call on hold" else formatSNSCallTime(seconds),
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 16.sp
        )

        Spacer(Modifier.height(34.dp))

        if (showDialpad) {
            SNSCallDialpad(onDtmf)
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SNSGridControl(
                        Icons.Default.RadioButtonChecked,
                        "Recording",
                        onClick = onRecording
                    )

                    SNSGridControl(
                        Icons.Default.Pause,
                        if (held) "Resume" else "Hold",
                        selected = held,
                        onClick = onHold
                    )

                    SNSGridControl(
                        Icons.Default.Add,
                        "Add call",
                        onClick = onAddCall
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SNSGridControl(
                        if (muted) Icons.Default.MicOff else Icons.Default.Mic,
                        "Mute",
                        selected = muted,
                        onClick = onMute
                    )

                    SNSGridControl(
                        Icons.Default.Videocam,
                        "Video call",
                        onClick = onVideo
                    )

                    SNSGridControl(
                        Icons.Default.Notes,
                        "Notes",
                        onClick = onNotes
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SNSGridControl(
                        Icons.Default.VolumeUp,
                        "Speaker",
                        selected = speakerOn,
                        onClick = onSpeaker
                    )

                    SNSGridControl(
                        Icons.Default.CallEnd,
                        "End",
                        isEnd = true,
                        onClick = onEnd
                    )

                    SNSGridControl(
                        Icons.Default.Dialpad,
                        "Dial pad",
                        onClick = onKeypad
                    )
                }
            }
        }
    }
}

@Composable
private fun SNSGridControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean = false,
    isEnd: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current

    loadSNSCallUiStyle(context)

    val shape =
        if (SNSCallUiStyleState.buttonShape.value == "चौकोर") {
            RoundedCornerShape(17.dp)
        } else {
            CircleShape
        }

    Column(
        modifier = Modifier.width(88.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(if (isEnd) 82.dp else 72.dp)
                .clip(shape)
                .background(
                    when {
                        isEnd -> SNSRed
                        selected -> Color(0xFFF4F4F7)
                        else -> Color(0xFF1F1F24)
                    }
                )
                .border(
                    width = SNSCallUiStyleState.outlineWidth.floatValue.dp,
                    color = SNSCallUiStyleState.outlineColor.value,
                    shape = shape
                )
                .clickable {
                    onClick()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) {
                    Color(0xFF24242B)
                } else {
                    SNSCallUiStyleState.iconColor.value
                },
                modifier = Modifier.size(
                    if (isEnd) 34.dp else 30.dp
                )
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            label,
            color = Color.White,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2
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
            .background(Color(0xFF141418))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        keys.forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { digit ->
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2A2A32))
                            .clickable {
                                onDtmf(digit)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            digit.toString(),
                            color = Color.White,
                            fontSize = 23.sp,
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
    displayName: String,
    number: String,
    photoUri: String?,
    onCallAgain: () -> Unit,
    onMessage: () -> Unit,
    onAddContact: () -> Unit,
    onAddTag: () -> Unit,
    onBlock: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(
                horizontal = 24.dp,
                vertical = 28.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))

        Text(
            "Call ended",
            color = Color(0xFFB46B70),
            fontSize = 28.sp,
            fontWeight = FontWeight.Normal
        )

        Spacer(Modifier.height(88.dp))

        Text(
            displayName,
            color = Color(0xFF171717),
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        if (displayName != number) {
            Spacer(Modifier.height(8.dp))

            Text(
                number,
                color = Color(0xFF333333),
                fontSize = 19.sp
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Block",
                color = Color(0xFF444444),
                fontSize = 16.sp,
                modifier = Modifier.clickable {
                    onBlock()
                }
            )

            Text(
                "Add to Contacts",
                color = Color(0xFF444444),
                fontSize = 16.sp,
                modifier = Modifier.clickable {
                    onAddContact()
                }
            )

            Text(
                "Add tag",
                color = Color(0xFF444444),
                fontSize = 16.sp,
                modifier = Modifier.clickable {
                    onAddTag()
                }
            )
        }

        Spacer(Modifier.height(72.dp))

        val context = LocalContext.current

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EndActionCircle(
                Icons.Default.Call,
                "Call",
                SNSGreen,
                onCallAgain
            )

            EndActionCircle(
                Icons.Default.Message,
                "Message",
                SNSBlue,
                onMessage
            )

            EndActionCircle(
                Icons.Default.Videocam,
                "Video",
                SNSGreen
            ) {
                Toast.makeText(
                    context,
                    "Video call विकल्प उपलब्ध कॉल ऐप से शुरू करें।",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        Spacer(Modifier.height(105.dp))
    }
}

@Composable
private fun EndActionCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(80.dp)
            .clip(CircleShape)
            .background(color)
            .clickable {
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(34.dp)
        )
    }
}

private fun formatSNSCallTime(seconds: Int): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60

    return "%02d:%02d".format(
        minutes,
        remainingSeconds
    )
}
