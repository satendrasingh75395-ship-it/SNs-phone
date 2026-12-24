
package com.sns.phone

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val SNS_BG_PREF = "sns_call_background"
private const val SNS_PHOTO_URI = "photo_uri"
private const val SNS_VIDEO_URI = "video_uri"

private val SNSBlue = Color(0xFF2196F3)
private val SNSPurple = Color(0xFF7655C8)
private val SNSGreen = Color(0xFF16A36A)
private val SNSRed = Color(0xFFE53935)
private val SNSGlass = Color(0x663D3D43)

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
    val backgroundPreset = mutableStateOf("Default")
    val loaded = mutableStateOf(false)

    // Call effects
    val effectName = mutableStateOf("Spotlight")
    val effectColor = mutableStateOf(Color(0xFF0088FF))
    val effectSpeed = mutableFloatStateOf(1f)
    val effectIntensity = mutableFloatStateOf(0.85f)
    val effectWidth = mutableFloatStateOf(6f)
    val effectTransparency = mutableFloatStateOf(0.85f)
}

private fun loadSNSCallUiStyle(context: Context) {
    if (SNSCallUiStyleState.loaded.value) return

    val prefs = context.getSharedPreferences(SNS_BG_PREF, Context.MODE_PRIVATE)

    SNSCallUiStyleState.outlineColor.value =
        Color(prefs.getLong("control_outline_color", android.graphics.Color.WHITE.toLong()).toULong())

    SNSCallUiStyleState.iconColor.value =
        Color(prefs.getLong("control_icon_color", android.graphics.Color.WHITE.toLong()).toULong())

    SNSCallUiStyleState.outlineWidth.floatValue =
        prefs.getFloat("control_outline_width", 1.5f).coerceIn(0.5f, 4f)

    SNSCallUiStyleState.buttonShape.value =
        prefs.getString("control_button_shape", "गोल") ?: "गोल"

    SNSCallUiStyleState.backgroundPreset.value =
        prefs.getString("call_background_preset", "Default") ?: "Default"

    SNSCallUiStyleState.effectName.value =
        prefs.getString("sns_effect", "Spotlight") ?: "Spotlight"

    SNSCallUiStyleState.effectColor.value =
        Color(prefs.getLong("sns_effect_color", 0xFF0088FFFF.toLong()).toULong())

    SNSCallUiStyleState.effectSpeed.floatValue =
        prefs.getFloat("sns_effect_speed", 1f).coerceIn(0.3f, 3f)

    SNSCallUiStyleState.effectIntensity.floatValue =
        prefs.getFloat("sns_effect_intensity", 0.85f).coerceIn(0.1f, 1f)

    SNSCallUiStyleState.effectWidth.floatValue =
        prefs.getFloat("sns_effect_width", 6f).coerceIn(2f, 16f)

    SNSCallUiStyleState.effectTransparency.floatValue =
        prefs.getFloat("sns_effect_alpha", 0.85f).coerceIn(0.1f, 1f)

    SNSCallUiStyleState.loaded.value = true
}

private fun saveSNSCallUiStyle(context: Context) {
    context.getSharedPreferences(SNS_BG_PREF, Context.MODE_PRIVATE).edit()
        .putLong("control_outline_color", SNSCallUiStyleState.outlineColor.value.value.toLong())
        .putLong("control_icon_color", SNSCallUiStyleState.iconColor.value.value.toLong())
        .putFloat("control_outline_width", SNSCallUiStyleState.outlineWidth.floatValue)
        .putString("control_button_shape", SNSCallUiStyleState.buttonShape.value)
        .putString("call_background_preset", SNSCallUiStyleState.backgroundPreset.value)
        .putString("sns_effect", SNSCallUiStyleState.effectName.value)
        .putLong("sns_effect_color", SNSCallUiStyleState.effectColor.value.value.toLong())
        .putFloat("sns_effect_speed", SNSCallUiStyleState.effectSpeed.floatValue)
        .putFloat("sns_effect_intensity", SNSCallUiStyleState.effectIntensity.floatValue)
        .putFloat("sns_effect_width", SNSCallUiStyleState.effectWidth.floatValue)
        .putFloat("sns_effect_alpha", SNSCallUiStyleState.effectTransparency.floatValue)
        .apply()
}

private data class SNSCallerInfo(
    val displayName: String,
    val photoUri: String?
)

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
                SNSCallScreen(
                    onFinish = {
                        if (SNSActiveCall.isIncomingCall.value) {
                            runCatching {
                                startActivity(
                                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                                )
                            }
                        }
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun SNSCallScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { loadSNSCallUiStyle(context) }

    var showCallCustomize by remember { mutableStateOf(false) }
    val call by SNSActiveCall.currentCall
    val callEnded by SNSActiveCall.callEnded

    val number = call?.details?.handle?.schemeSpecificPart
        ?: SNSActiveCall.lastNumber.value.ifBlank { "Unknown number" }

    val callerInfo = remember(number) { lookupSNSCaller(context, number) }
    val displayName = callerInfo.displayName

    var seconds by remember { mutableIntStateOf(0) }
    var showDialpad by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var recordingNotice by remember { mutableStateOf(false) }

    val isIncoming = call?.state == Call.STATE_RINGING
    val isEnded = callEnded ||
        call?.state == Call.STATE_DISCONNECTED ||
        call?.state == Call.STATE_DISCONNECTING ||
        call == null

    LaunchedEffect(call) {
        seconds = 0
        while (true) {
            delay(1000)
            if (call?.state == Call.STATE_ACTIVE) seconds++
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
            .background(Color(0xFF100F18))
    ) {
        SNSPhoneCallBackgroundLayer()

        when {
            isEnded -> SNSCallEndedScreen(
                displayName = displayName,
                number = number,
                photoUri = callerInfo.photoUri,
                onCallAgain = {
                    context.startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}"))
                    )
                    onFinish()
                },
                onMessage = {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
                    )
                    onFinish()
                },
                onAddContact = {
                    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                        type = ContactsContract.RawContacts.CONTENT_TYPE
                        putExtra(ContactsContract.Intents.Insert.PHONE, number)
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
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_BLOCKED_NUMBERS))
                    }.onFailure {
                        Toast.makeText(
                            context,
                            "Blocked Numbers सेटिंग इस फोन में उपलब्ध नहीं है।",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )

            isIncoming -> SNSIncomingScreen(
                displayName = displayName,
                number = number,
                photoUri = callerInfo.photoUri,
                onAnswer = { call?.let { SNSInCallService.instance?.answer(it) } },
                onReject = { call?.let { SNSInCallService.instance?.reject(it) } }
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
                onKeypad = { showDialpad = !showDialpad },
                onEnd = { call?.let { SNSInCallService.instance?.endCall(it) } },
                onDtmf = { digit ->
                    call?.let {
                        SNSInCallService.instance?.sendDtmf(it, digit)
                        SNSInCallService.instance?.stopDtmf(it)
                    }
                },
                onAddCall = { context.startActivity(Intent(Intent.ACTION_DIAL)) },
                onBluetooth = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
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
                onNotes = { showNotes = true },
                onRecording = { recordingNotice = true }
            )
        }

        // Animated call effect is drawn over the call screen.
        SNSCallEffectOverlay(Modifier.fillMaxSize())

        SNSCallOverflowMenu(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 28.dp, end = 16.dp),
            onCustomize = { showCallCustomize = true }
        )
    }

    if (showCallCustomize) {
        SNSCallCustomizeDialog(onDismiss = { showCallCustomize = false })
    }

    if (showNotes) {
        AlertDialog(
            onDismissRequest = { showNotes = false },
            title = { Text("Call Notes") },
            text = {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    placeholder = { Text("इस कॉल के नोट्स लिखें") }
                )
            },
            confirmButton = {
                TextButton(onClick = { showNotes = false }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNotes = false }) { Text("Close") }
            }
        )
    }

    if (recordingNotice) {
        AlertDialog(
            onDismissRequest = { recordingNotice = false },
            title = { Text("Call Recording") },
            text = {
                Text(
                    "इस स्क्रीन का Recording बटन अभी केवल स्थिति दिखाता है। " +
                        "Android और डिवाइस की अनुमति के बिना कॉल ऑडियो रिकॉर्डिंग शुरू नहीं की जाती।"
                )
            },
            confirmButton = {
                TextButton(onClick = { recordingNotice = false }) { Text("OK") }
            }
        )
    }
}

/* ---------------------------------------------------------
   CUSTOMIZE DIALOG: EFFECT / COLOUR / ADVANCED
   --------------------------------------------------------- */

@Composable
private fun SNSCallCustomizeDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    loadSNSCallUiStyle(context)

    var selectedTab by remember { mutableIntStateOf(0) }

    val effects = listOf(
        "Bubble", "Multicolour", "Glow", "Glitter",
        "Eclipse", "Echo", "Spotlight"
    )

    val colours = listOf(
        Color(0xFF0088FF),
        Color(0xFF00E5FF),
        Color(0xFF00D879),
        Color(0xFFFFD000),
        Color(0xFFFF3D8D),
        Color(0xFFB45CFF),
        Color.White,
        Color(0xFFFF5722)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Call Screen Customize") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    listOf("Effect", "Colour", "Advanced").forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> {
                        Text("अपना कॉल इफेक्ट चुनें", fontWeight = FontWeight.SemiBold)

                        effects.chunked(2).forEach { rowEffects ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowEffects.forEach { effect ->
                                    FilterChip(
                                        selected = SNSCallUiStyleState.effectName.value == effect,
                                        onClick = {
                                            SNSCallUiStyleState.effectName.value = effect
                                        },
                                        label = { Text(effect) }
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        Text("इफेक्ट का रंग चुनें", fontWeight = FontWeight.SemiBold)

                        colours.chunked(4).forEach { rowColours ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                rowColours.forEach { colour ->
                                    Box(
                                        modifier = Modifier
                                            .size(43.dp)
                                            .clip(CircleShape)
                                            .background(colour)
                                            .border(
                                                width = if (
                                                    SNSCallUiStyleState.effectColor.value == colour
                                                ) 4.dp else 1.dp,
                                                color = if (
                                                    SNSCallUiStyleState.effectColor.value == colour
                                                ) Color.White else Color.Gray,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                SNSCallUiStyleState.effectColor.value = colour
                                            }
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        Text(
                            "इफेक्ट की स्पीड: ${"%.1f".format(SNSCallUiStyleState.effectSpeed.floatValue)}x"
                        )
                        Slider(
                            value = SNSCallUiStyleState.effectSpeed.floatValue,
                            onValueChange = {
                                SNSCallUiStyleState.effectSpeed.floatValue = it
                            },
                            valueRange = 0.3f..3f
                        )

                        Text(
                            "इफेक्ट की ताकत: ${(SNSCallUiStyleState.effectIntensity.floatValue * 100).toInt()}%"
                        )
                        Slider(
                            value = SNSCallUiStyleState.effectIntensity.floatValue,
                            onValueChange = {
                                SNSCallUiStyleState.effectIntensity.floatValue = it
                            },
                            valueRange = 0.1f..1f
                        )

                        Text(
                            "बॉर्डर की मोटाई: ${"%.1f".format(SNSCallUiStyleState.effectWidth.floatValue)}"
                        )
                        Slider(
                            value = SNSCallUiStyleState.effectWidth.floatValue,
                            onValueChange = {
                                SNSCallUiStyleState.effectWidth.floatValue = it
                            },
                            valueRange = 2f..16f
                        )

                        Text(
                            "पारदर्शिता: ${(SNSCallUiStyleState.effectTransparency.floatValue * 100).toInt()}%"
                        )
                        Slider(
                            value = SNSCallUiStyleState.effectTransparency.floatValue,
                            onValueChange = {
                                SNSCallUiStyleState.effectTransparency.floatValue = it
                            },
                            valueRange = 0.1f..1f
                        )

                        Text("बटन का आकार")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = SNSCallUiStyleState.buttonShape.value == "गोल",
                                onClick = {
                                    SNSCallUiStyleState.buttonShape.value = "गोल"
                                },
                                label = { Text("गोल") }
                            )
                            FilterChip(
                                selected = SNSCallUiStyleState.buttonShape.value == "चौकोर",
                                onClick = {
                                    SNSCallUiStyleState.buttonShape.value = "चौकोर"
                                },
                                label = { Text("चौकोर") }
                            )
                        }
                    }
                }

                Divider()

                Text("Live Preview", fontWeight = FontWeight.SemiBold)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(125.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF101522))
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                        Text("SNS Phone", color = Color.White)
                        Text(
                            SNSCallUiStyleState.effectName.value,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }

                    SNSCallEffectOverlay(Modifier.fillMaxSize())
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    saveSNSCallUiStyle(context)
                    onDismiss()
                }
            ) {
                Text("हो गया")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("बंद करें")
            }
        }
    )
}

/* ---------------------------------------------------------
   SEVEN ANIMATED CALL EFFECTS
   --------------------------------------------------------- */

@Composable
private fun SNSCallEffectOverlay(modifier: Modifier = Modifier) {
    val effect = SNSCallUiStyleState.effectName.value
    val colour = SNSCallUiStyleState.effectColor.value
    val speed = SNSCallUiStyleState.effectSpeed.floatValue
    val intensity = SNSCallUiStyleState.effectIntensity.floatValue
    val width = SNSCallUiStyleState.effectWidth.floatValue
    val transparency = SNSCallUiStyleState.effectTransparency.floatValue

    val transition = rememberInfiniteTransition(label = "SNSCallEffects")

    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (3000 / speed.coerceAtLeast(0.3f)).toInt(),
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "effectProgress"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (1500 / speed.coerceAtLeast(0.3f)).toInt(),
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "effectPulse"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val alpha = (intensity * transparency).coerceIn(0f, 1f)
        val stroke = width.dp.toPx()

        when (effect) {
            "Spotlight" -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colour.copy(alpha = alpha * 0.55f),
                            colour.copy(alpha = alpha * 0.18f),
                            Color.Transparent
                        ),
                        center = androidx.compose.ui.geometry.Offset(
                            w / 2f,
                            h * 0.12f
                        ),
                        radius = h * 0.72f
                    )
                )

                drawRoundRect(
                    color = colour.copy(alpha = alpha * pulse),
                    style = Stroke(stroke),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx())
                )
            }

            "Eclipse" -> {
                val radius = (progress * h * 0.65f).coerceAtLeast(2f)

                drawCircle(
                    color = colour.copy(alpha = alpha * (1f - progress).coerceAtLeast(0.05f)),
                    radius = radius,
                    center = androidx.compose.ui.geometry.Offset(w / 2f, h / 2f),
                    style = Stroke(stroke)
                )

                drawCircle(
                    color = colour.copy(alpha = alpha * pulse),
                    radius = h * 0.18f,
                    center = androidx.compose.ui.geometry.Offset(w / 2f, h / 2f),
                    style = Stroke(stroke)
                )
            }

            "Glow" -> {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(
                            colour.copy(alpha = alpha * pulse),
                            colour.copy(alpha = alpha * 0.25f),
                            colour.copy(alpha = alpha * pulse)
                        )
                    ),
                    style = Stroke(stroke * 2f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(30.dp.toPx())
                )

                drawRoundRect(
                    color = colour.copy(alpha = alpha * 0.65f),
                    style = Stroke(stroke),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(30.dp.toPx())
                )
            }

            "Multicolour" -> {
                val colours = listOf(
                    Color.Red,
                    Color.Yellow,
                    Color.Green,
                    Color.Cyan,
                    Color.Blue,
                    Color.Magenta,
                    Color.Red
                )

                drawRoundRect(
                    brush = Brush.sweepGradient(
                        colors = colours,
                        center = androidx.compose.ui.geometry.Offset(w / 2f, h / 2f)
                    ),
                    alpha = alpha * pulse,
                    style = Stroke(stroke * 2f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx())
                )
            }

            "Glitter" -> {
                drawRoundRect(
                    color = colour.copy(alpha = alpha * 0.8f),
                    style = Stroke(stroke),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx())
                )

                for (i in 0 until 42) {
                    val x = ((i * 73f + progress * w * 1.8f) % w)
                    val y = ((i * 137f) % h)
                    val sparkleAlpha =
                        (0.25f + 0.75f * pulse) * alpha

                    drawCircle(
                        color = if (i % 3 == 0) Color.White.copy(alpha = sparkleAlpha)
                        else colour.copy(alpha = sparkleAlpha),
                        radius = if (i % 4 == 0) 3.dp.toPx() else 1.7.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(x, y)
                    )
                }
            }

            "Echo" -> {
                for (i in 0..3) {
                    val offset = (progress + i * 0.25f) % 1f
                    val y = h * offset

                    drawLine(
                        color = colour.copy(
                            alpha = alpha * (1f - offset).coerceAtLeast(0.12f)
                        ),
                        start = androidx.compose.ui.geometry.Offset(0f, y),
                        end = androidx.compose.ui.geometry.Offset(w * 0.16f, y),
                        strokeWidth = stroke
                    )

                    drawLine(
                        color = colour.copy(
                            alpha = alpha * (1f - offset).coerceAtLeast(0.12f)
                        ),
                        start = androidx.compose.ui.geometry.Offset(w, y),
                        end = androidx.compose.ui.geometry.Offset(w * 0.84f, y),
                        strokeWidth = stroke
                    )
                }

                drawRoundRect(
                    color = colour.copy(alpha = alpha * 0.7f),
                    style = Stroke(stroke),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx())
                )
            }

            "Bubble" -> {
                drawRoundRect(
                    color = colour.copy(alpha = alpha * 0.75f),
                    style = Stroke(stroke),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(28.dp.toPx())
                )

                for (i in 0 until 14) {
                    val phase = (progress + i * 0.071f) % 1f
                    val x = ((i * 91f) % w)
                    val y = h * (1f - phase)
                    val radius = (4f + (i % 4) * 2f) * pulse

                    drawCircle(
                        color = colour.copy(
                            alpha = alpha * (1f - phase).coerceAtLeast(0.1f)
                        ),
                        radius = radius.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(x, y),
                        style = Stroke(2.dp.toPx())
                    )
                }
            }
        }
    }
}

/* ---------------------------------------------------------
   CONTACT LOOKUP AND AVATAR
   --------------------------------------------------------- */

private fun lookupSNSCaller(context: Context, number: String): SNSCallerInfo {
    if (number.isBlank() || number == "Unknown number") {
        return SNSCallerInfo(number.ifBlank { "Unknown number" }, null)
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

                if (name.isNotBlank()) SNSCallerInfo(name, photo)
                else SNSCallerInfo(number, photo)
            } else {
                SNSCallerInfo(number, null)
            }
        } ?: SNSCallerInfo(number, null)
    }.getOrDefault(SNSCallerInfo(number, null))
}

@Composable
private fun SNSCallerAvatar(
    displayName: String,
    photoUri: String?,
    size: androidx.compose.ui.unit.Dp,
    darkStyle: Boolean = true
) {
    val context = LocalContext.current

    val bitmap = remember(photoUri) {
        if (photoUri.isNullOrBlank()) null
        else runCatching {
            context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
                BitmapFactory.decodeStream(it)
            }
        }.getOrNull()
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(SNSBlue, SNSPurple))),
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

/* ---------------------------------------------------------
   CALL BACKGROUND
   --------------------------------------------------------- */

@Composable
private fun SNSPhoneCallBackgroundLayer() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(SNS_BG_PREF, Context.MODE_PRIVATE)
    }

    if (!SNSCallBackgroundState.loaded) {
        SNSCallBackgroundState.photoUri.value = prefs.getString(SNS_PHOTO_URI, null)
        SNSCallBackgroundState.videoUri.value = prefs.getString(SNS_VIDEO_URI, null)
        SNSCallBackgroundState.loaded = true
    }

    val photoUri by SNSCallBackgroundState.photoUri
    val videoUri by SNSCallBackgroundState.videoUri

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    when (SNSCallUiStyleState.backgroundPreset.value) {
                        "Blue" -> listOf(
                            Color(0xFF071D49),
                            Color(0xFF1565C0),
                            Color(0xFF08152E)
                        )
                        "Green" -> listOf(
                            Color(0xFF063B2B),
                            Color(0xFF159B68),
                            Color(0xFF08251D)
                        )
                        "Purple" -> listOf(
                            Color(0xFF261044),
                            Color(0xFF7655C8),
                            Color(0xFF160D2B)
                        )
                        "Black" -> listOf(
                            Color.Black,
                            Color(0xFF25252B),
                            Color.Black
                        )
                        else -> listOf(
                            Color(0xFF11101D),
                            Color(0xFF172E56),
                            Color(0xFF302052),
                            Color(0xFF160F19)
                        )
                    }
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
                    context.contentResolver.openInputStream(Uri.parse(photoUri))?.use {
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

        Box(Modifier.fillMaxSize().background(Color(0x990A0A14)))
    }
}

/* ---------------------------------------------------------
   OVERFLOW MENU AND BACKGROUND PICKERS
   --------------------------------------------------------- */

@Composable
private fun SNSCallOverflowMenu(
    modifier: Modifier = Modifier,
    onCustomize: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(SNS_BG_PREF, Context.MODE_PRIVATE)
    }

    var expanded by remember { mutableStateOf(false) }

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
            onClick = { expanded = true },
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
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Customize Call Screen") },
                leadingIcon = { Icon(Icons.Default.Tune, null) },
                onClick = {
                    expanded = false
                    onCustomize()
                }
            )

            DropdownMenuItem(
                text = { Text("फोटो लगाएँ") },
                leadingIcon = { Icon(Icons.Default.Image, null) },
                onClick = {
                    expanded = false
                    photoPicker.launch(arrayOf("image/*"))
                }
            )

            DropdownMenuItem(
                text = { Text("वीडियो लगाएँ") },
                leadingIcon = { Icon(Icons.Default.Videocam, null) },
                onClick = {
                    expanded = false
                    videoPicker.launch(arrayOf("video/*"))
                }
            )

            DropdownMenuItem(
                text = { Text("बैकग्राउंड हटाएँ") },
                leadingIcon = { Icon(Icons.Default.Delete, null) },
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

/* ---------------------------------------------------------
   INCOMING CALL SCREEN
   --------------------------------------------------------- */

@Composable
private fun SNSIncomingScreen(
    displayName: String,
    number: String,
    photoUri: String?,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFF7F8FF),
                        Color(0xFFDCEBFF),
                        Color(0xFFB7C9F5),
                        Color(0xFF7C83D6)
                    )
                )
            )
            .padding(horizontal = 28.dp, vertical = 92.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Incoming call", color = Color(0xFF33334A), fontSize = 16.sp)
            Spacer(Modifier.height(38.dp))

            SNSCallerAvatar(displayName, photoUri, 116.dp)

            Spacer(Modifier.height(22.dp))

            Text(
                displayName,
                color = Color(0xFF171727),
                fontSize = 29.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            if (displayName != number) {
                Spacer(Modifier.height(5.dp))
                Text(number, color = Color(0xFF42425A), fontSize = 15.sp)
            }

            Spacer(Modifier.height(18.dp))
            Text("मोबाइल कॉल", color = Color(0xFF55556A), fontSize = 14.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IncomingActionButton(
                icon = Icons.Default.CallEnd,
                label = "Decline",
                color = SNSRed,
                onClick = onReject
            )

            IncomingActionButton(
                icon = Icons.Default.Call,
                label = "Answer",
                color = SNSGreen,
                onClick = onAnswer
            )
        }
    }
}

@Composable
private fun IncomingActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(72.dp)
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

        Spacer(Modifier.height(9.dp))
        Text(label, color = Color(0xFF27273A), fontSize = 14.sp)
    }
}

/* ---------------------------------------------------------
   ACTIVE CALL SCREEN
   --------------------------------------------------------- */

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
            .padding(horizontal = 20.dp, vertical = 76.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (held) "On hold" else "Call in progress",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 16.sp
        )

        Spacer(Modifier.height(28.dp))
        SNSCallerAvatar(displayName, photoUri, 94.dp)
        Spacer(Modifier.height(18.dp))

        Text(
            displayName,
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        if (displayName != number) {
            Text(number, color = Color.White.copy(alpha = 0.82f), fontSize = 15.sp)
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

    val shape = if (SNSCallUiStyleState.buttonShape.value == "चौकोर") {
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
                        else -> Color(0x6644444D)
                    }
                )
                .border(
                    width = SNSCallUiStyleState.outlineWidth.floatValue.dp,
                    color = SNSCallUiStyleState.outlineColor.value,
                    shape = shape
                )
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) Color(0xFF24242B)
                else SNSCallUiStyleState.iconColor.value,
                modifier = Modifier.size(if (isEnd) 34.dp else 30.dp)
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

/* ---------------------------------------------------------
   CALL DIALPAD
   --------------------------------------------------------- */

@Composable
private fun SNSCallDialpad(onDtmf: (Char) -> Unit) {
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
            .background(Color(0xAA181820))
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
                            .background(Color(0x665C5C68))
                            .clickable { onDtmf(digit) },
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

/* ---------------------------------------------------------
   CALL ENDED SCREEN
   --------------------------------------------------------- */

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
            .padding(horizontal = 24.dp, vertical = 28.dp),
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
            Text(number, color = Color(0xFF333333), fontSize = 19.sp)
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
                modifier = Modifier.clickable { onBlock() }
            )

            Text(
                "Add to Contacts",
                color = Color(0xFF444444),
                fontSize = 16.sp,
                modifier = Modifier.clickable { onAddContact() }
            )

            Text(
                "Add tag",
                color = Color(0xFF444444),
                fontSize = 16.sp,
                modifier = Modifier.clickable { onAddTag() }
            )
        }

        Spacer(Modifier.height(72.dp))

        val context = LocalContext.current

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            EndActionCircle("C", SNSGreen, onCallAgain)
            EndActionCircle("M", SNSBlue, onMessage)

            EndActionCircle("V", SNSGreen) {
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
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(86.dp)
            .clip(CircleShape)
            .background(color)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatSNSCallTime(seconds: Int): String {
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return "%02d:%02d".format(minutes, remainingSeconds)
}
