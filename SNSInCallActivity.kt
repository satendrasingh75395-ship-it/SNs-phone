

package com.sns.phone

import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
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
import androidx.compose.ui.unit.dp

class SNSInCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SNSCallScreen()
        }
    }
}

@Composable
private fun SNSCallScreen() {
    val call by SNSActiveCall.currentCall
    val route by SNSActiveCall.route
    val muted by SNSActiveCall.muted

    var keypad by remember { mutableStateOf(false) }

    val number =
        call?.details?.handle?.schemeSpecificPart ?: "Unknown number"

    val status = when (call?.state) {
        Call.STATE_RINGING -> "Incoming call"
        Call.STATE_DIALING -> "Dialing"
        Call.STATE_CONNECTING -> "Connecting"
        Call.STATE_ACTIVE -> "Connected"
        Call.STATE_HOLDING -> "On hold"
        Call.STATE_DISCONNECTED -> "Call ended"
        else -> "Phone"
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFFD59A63),
            background = Color(0xFF171514),
            surface = Color(0xFF292321)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF171514))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                status,
                color = Color(0xFFD59A63),
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(Modifier.height(18.dp))

            Text(
                number,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium
            )

            Spacer(Modifier.height(32.dp))

            if (call?.state == Call.STATE_RINGING) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Button(
                        onClick = {
                            call?.let {
                                SNSInCallService.instance?.answer(it)
                            }
                        }
                    ) {
                        Text("Answer")
                    }

                    Button(
                        onClick = {
                            call?.let {
                                SNSInCallService.instance?.reject(it)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red
                        )
                    ) {
                        Text("Reject")
                    }
                }
            } else if (call != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            SNSInCallService.instance?.speaker(
                                route != CallAudioState.ROUTE_SPEAKER
                            )
                        }
                    ) {
                        Text(
                            if (route == CallAudioState.ROUTE_SPEAKER)
                                "Speaker ON"
                            else
                                "Speaker"
                        )
                    }

                    Button(
                        onClick = {
                            SNSInCallService.instance?.mute(!muted)
                        }
                    ) {
                        Text(if (muted) "Unmute" else "Mute")
                    }

                    Button(
                        onClick = {
                            call?.let {
                                SNSInCallService.instance?.hold(it)
                            }
                        }
                    ) {
                        Text(
                            if (call?.state == Call.STATE_HOLDING)
                                "Resume"
                            else
                                "Hold"
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Button(onClick = { keypad = !keypad }) {
                    Text(if (keypad) "Hide keypad" else "Keypad")
                }

                if (keypad) {
                    listOf("123", "456", "789", "*0#").forEach { line ->
                        Row(horizontalArrangement = Arrangement.Center) {
                            line.forEach { ch ->
                                FilledTonalButton(
                                    onClick = {
                                        call?.playDtmfTone(ch)
                                        call?.stopDtmfTone()
                                    },
                                    modifier = Modifier
                                        .padding(3.dp)
                                        .size(58.dp),
                                    shape = CircleShape
                                ) {
                                    Text(ch.toString())
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = { call?.disconnect() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFB3261E)
                    )
                ) {
                    Text("End Call")
                }
            } else {
                Text("No active call", color = Color.White)
            }
        }
    }
}
