package com.sns.phone

import android.os.Bundle
import android.telecom.Call
import android.telecom.VideoProfile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CallBg = Color(0xFF101820)
private val CallCard = Color(0xFF202D38)
private val CallGreen = Color(0xFF19B66A)
private val CallRed = Color(0xFFE53945)

class SNSInCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                SNSCallScreen(
                    onFinish = { finish() }
                )
            }
        }
    }
}

@Composable
private fun SNSCallScreen(onFinish: () -> Unit) {
    val call by SNSActiveCall.currentCall

    var showKeypad by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }

    val name = call?.details?.handle
        ?.schemeSpecificPart ?: "Unknown"

    val ringing = call?.state == Call.STATE_RINGING
    val dialing = call?.state == Call.STATE_DIALING ||
            call?.state == Call.STATE_CONNECTING
    val holding = call?.state == Call.STATE_HOLDING

    LaunchedEffect(call) {
        if (call == null) onFinish()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CallBg)
            .padding(horizontal = 24.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "SNS PHONE",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(48.dp))

            Box(
                modifier = Modifier
                    .size(112.dp)
                    .background(CallCard, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                name,
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(10.dp))

            Text(
                when {
                    ringing -> "Incoming call"
                    dialing -> "Calling..."
                    holding -> "Call on hold"
                    call?.state == Call.STATE_ACTIVE -> "Connected"
                    else -> "Call"
                },
                color = Color.LightGray,
                fontSize = 16.sp
            )
        }

        if (showKeypad) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                listOf("123", "456", "789", "*0#").forEach { row ->
                    Row {
                        row.forEach { digit ->
                            Button(
                                onClick = {
                                    call?.playDtmfTone(digit)
                                    call?.stopDtmfTone()
                                },
                                modifier = Modifier
                                    .padding(5.dp)
                                    .size(65.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CallCard
                                )
                            ) {
                                Text(
                                    digit.toString(),
                                    color = Color.White,
                                    fontSize = 22.sp
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(25.dp)
                ) {
                    CallControl(
                        "Mute",
                        muted,
                        { muted = !muted
                            InCallServiceAction.mute(muted)
                        }
                    )
                    CallControl(
                        "Keypad",
                        false,
                        { showKeypad = true }
                    )
                    CallControl(
                        "Speaker",
                        speaker,
                        { speaker = !speaker
                            InCallServiceAction.speaker(speaker)
                        }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(25.dp)
                ) {
                    CallControl(
                        "Hold",
                        holding,
                        {
                            call?.let {
                                InCallServiceAction.hold(it)
                            }
                        }
                    )
                    CallControl(
                        "Bluetooth",
                        false,
                        {
                            InCallServiceAction.speaker(true)
                        }
                    )
                    CallControl(
                        "Add call",
                        false,
                        { }
                    )
                }
            }
        }

        if (showKeypad) {
            TextButton(
                onClick = { showKeypad = false }
            ) {
                Text("Hide Keypad", color = Color.White)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (ringing) {
                ActionButton(
                    "Reject",
                    CallRed
                ) {
                    call?.let { InCallServiceAction.reject(it) }
                    onFinish()
                }

                ActionButton(
                    "Answer",
                    CallGreen
                ) {
                    call?.let { InCallServiceAction.answer(it) }
                }
            } else {
                ActionButton(
                    "End Call",
                    CallRed
                ) {
                    call?.disconnect()
                    onFinish()
                }
            }
        }
    }
}

@Composable
private fun CallControl(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.size(66.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (active) CallGreen else CallCard
            )
        ) {
            Text(
                when (label) {
                    "Mute" -> "M"
                    "Keypad" -> "⌗"
                    "Speaker" -> "S"
                    "Hold" -> "Ⅱ"
                    "Bluetooth" -> "B"
                    else -> "+"
                },
                color = Color.White,
                fontSize = 22.sp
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

@Composable
private fun ActionButton(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .height(58.dp)
            .width(125.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = color
        )
    ) {
        Text(
            label,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

private object InCallServiceAction {
    fun mute(on: Boolean) {
        SNSInCallService.instance?.mute(on)
    }

    fun speaker(on: Boolean) {
        SNSInCallService.instance?.speaker(on)
    }

    fun hold(call: Call) {
        SNSInCallService.instance?.hold(call)
    }

    fun answer(call: Call) {
        SNSInCallService.instance?.answer(call)
    }

    fun reject(call: Call) {
        SNSInCallService.instance?.reject(call)
    }
}
