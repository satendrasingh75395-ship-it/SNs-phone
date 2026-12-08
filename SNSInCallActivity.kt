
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class SNSInCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                CallScreen()
            }
        }
    }
}

@Composable
fun CallScreen() {

    val call by SNSActiveCall.currentCall

    var isOnHold by remember {
        mutableStateOf(false)
    }

    val number = call?.details?.handle
        ?.schemeSpecificPart ?: "Unknown Number"

    val isIncoming = call?.state == Call.STATE_RINGING

    val callStatus = when (call?.state) {
        Call.STATE_RINGING -> "Incoming Call"
        Call.STATE_DIALING -> "Dialing..."
        Call.STATE_CONNECTING -> "Connecting..."
        Call.STATE_ACTIVE -> "Call Connected"
        Call.STATE_HOLDING -> "Call On Hold"
        else -> "Call"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101010))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text(
            callStatus,
            color = Color.White,
            fontSize = 23.sp
        )

        Spacer(Modifier.height(25.dp))

        Text(
            number,
            color = Color.White,
            fontSize = 28.sp
        )

        Spacer(Modifier.height(50.dp))

        if (call == null) {

            Text(
                "No active call",
                color = Color.LightGray
            )

        } else {

            if (isIncoming) {
                Button(
                    onClick = {
                        call?.answer(
                            VideoProfile.STATE_AUDIO_ONLY
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF00A843)
                    )
                ) {
                    Text("Answer")
                }

                Spacer(Modifier.height(15.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Button(
                    onClick = {
                        if (isOnHold) {
                            call?.unhold()
                        } else {
                            call?.hold()
                        }

                        isOnHold = !isOnHold
                    }
                ) {
                    Text(
                        if (isOnHold) "Resume" else "Hold"
                    )
                }

                Button(
                    onClick = {
                        call?.disconnect()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("End Call")
                }
            }
        }
    }
}
