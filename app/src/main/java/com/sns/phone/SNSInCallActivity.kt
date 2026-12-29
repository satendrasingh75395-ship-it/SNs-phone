package com.sns.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

class SNSInCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SNSInCallScreen(onClose = { finish() })
        }
    }
}

@Composable
fun SNSInCallScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val state by SNSActiveCall.callState.collectAsState()
    val number by SNSActiveCall.phoneNumber.collectAsState()
    val isMuted by SNSActiveCall.isMuted.collectAsState()
    val isSpeaker by SNSActiveCall.isSpeakerOn.collectAsState()
    val isHold by SNSActiveCall.isOnHold.collectAsState()

    var callDuration by remember { mutableIntStateOf(0) }

    // Edge Lighting Animation
    val infiniteTransition = rememberInfiniteTransition(label = "edgeGlow")
    val glowColor1 by infiniteTransition.animateColor(
        initialValue = Color(0xFF00FF7F),
        targetValue = Color(0xFF00BFFF),
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "glow1"
    )
    val glowColor2 by infiniteTransition.animateColor(
        initialValue = Color(0xFF00BFFF),
        targetValue = Color(0xFF39FF14),
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "glow2"
    )

    LaunchedEffect(state) {
        if (state == Call.STATE_ACTIVE) {
            while (true) {
                delay(1000)
                callDuration++
            }
        } else if (state == Call.STATE_DISCONNECTED) {
            delay(5000)
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B1410), Color(0xFF070A09), Color(0xFF0D1B14))
                )
            )
            .border(
                width = 4.dp,
                brush = Brush.linearGradient(listOf(glowColor1, glowColor2)),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Caller Header (Samsung style)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 56.dp)
            ) {
                Text(
                    text = when (state) {
                        Call.STATE_RINGING -> stringResource(R.string.incoming_call)
                        Call.STATE_DIALING -> stringResource(R.string.calling)
                        Call.STATE_ACTIVE -> formatSeconds(callDuration)
                        Call.STATE_DISCONNECTED -> stringResource(R.string.call_ended)
                        else -> stringResource(R.string.connecting)
                    },
                    color = Color(0xFF39FF14),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1A2922)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = Color(0xFF39FF14),
                        modifier = Modifier.size(48.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = number.ifEmpty { stringResource(R.string.unknown) },
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Bottom Controls
            when (state) {
                Call.STATE_RINGING -> {
                    SingleSwipeAnswerRejectBar(
                        rejectText = stringResource(R.string.swipe_reject),
                        answerText = stringResource(R.string.swipe_answer),
                        onAnswer = { SNSActiveCall.answer() },
                        onReject = { SNSActiveCall.rejectOrDisconnect() }
                    )
                }
                Call.STATE_ACTIVE, Call.STATE_DIALING, Call.STATE_HOLDING -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color(0xFF121C18).copy(alpha = 0.9f))
                            .padding(vertical = 24.dp, horizontal = 16.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
                        ) {
                            SamsungCallControlButton(
                                icon = Icons.Default.MicOff,
                                label = stringResource(R.string.mute),
                                active = isMuted,
                                onClick = { SNSActiveCall.toggleMute() }
                            )
                            SamsungCallControlButton(
                                icon = Icons.Default.Dialpad,
                                label = stringResource(R.string.keypad),
                                active = false,
                                onClick = {}
                            )
                            SamsungCallControlButton(
                                icon = Icons.Default.VolumeUp,
                                label = stringResource(R.string.speaker),
                                active = isSpeaker,
                                onClick = { SNSActiveCall.toggleSpeaker() }
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp)
                        ) {
                            SamsungCallControlButton(
                                icon = Icons.Default.Pause,
                                label = stringResource(R.string.hold),
                                active = isHold,
                                onClick = { SNSActiveCall.toggleHold() }
                            )
                            SamsungCallControlButton(
                                icon = Icons.Default.AddCall,
                                label = stringResource(R.string.add_call),
                                active = false,
                                onClick = {}
                            )
                            SamsungCallControlButton(
                                icon = Icons.Default.Bluetooth,
                                label = stringResource(R.string.bluetooth),
                                active = false,
                                onClick = {}
                            )
                        }
                        FloatingActionButton(
                            onClick = { SNSActiveCall.rejectOrDisconnect() },
                            containerColor = Color(0xFFE53935),
                            shape = CircleShape,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Icon(
                                Icons.Default.CallEnd,
                                contentDescription = stringResource(R.string.call_ended),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                Call.STATE_DISCONNECTED -> {
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF141F1A))
                            .padding(vertical = 20.dp)
                    ) {
                        PostCallActionIcon(
                            icon = Icons.Default.PersonAdd,
                            label = stringResource(R.string.save_contact),
                            tint = Color(0xFF39FF14)
                        ) {
                            val saveIntent = Intent(Intent.ACTION_INSERT).apply {
                                type = ContactsContract.Contacts.CONTENT_TYPE
                                putExtra(ContactsContract.Intents.Insert.PHONE, number)
                            }
                            context.startActivity(saveIntent)
                        }
                        PostCallActionIcon(
                            icon = Icons.Default.Message,
                            label = stringResource(R.string.message),
                            tint = Color.White
                        ) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:$number")))
                        }
                        PostCallActionIcon(
                            icon = Icons.Default.Block,
                            label = stringResource(R.string.block),
                            tint = Color(0xFFFFB74D)
                        ) {
                            val telecomManager = context.getSystemService(TelecomManager::class.java)
                            telecomManager?.createManageBlockedNumbersIntent()?.let {
                                context.startActivity(it)
                            }
                        }
                        PostCallActionIcon(
                            icon = Icons.Default.Close,
                            label = stringResource(R.string.close),
                            tint = Color(0xFFFF5252),
                            onClick = onClose
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SingleSwipeAnswerRejectBar(
    rejectText: String,
    answerText: String,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    val threshold = 210f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 28.dp)
            .height(76.dp)
            .clip(RoundedCornerShape(38.dp))
            .background(Color(0xFF17221D))
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("◀ $rejectText", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("$answerText ▶", color = Color(0xFF39FF14), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    when {
                        offsetX > 35f -> Color(0xFF39FF14)
                        offsetX < -35f -> Color(0xFFE53935)
                        else -> Color.White
                    }
                )
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                offsetX > threshold -> onAnswer()
                                offsetX < -threshold -> onReject()
                            }
                            offsetX = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            offsetX = (offsetX + dragAmount).coerceIn(-300f, 300f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun SamsungCallControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(if (active) Color(0xFF39FF14) else Color(0xFF1F2D27))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color.Black else Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, color = Color.LightGray, fontSize = 12.sp)
    }
}

@Composable
fun PostCallActionIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(0xFF1F2D27))
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, color = Color.LightGray, fontSize = 12.sp)
    }
}

fun formatSeconds(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}



