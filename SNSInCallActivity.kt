
package com.sns.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
    
    val waitingCall = SNSActiveCall.getRingingCall()
    val otherCall = SNSActiveCall.getOtherCall()

val waitingNumber =
    waitingCall?.details?.handle?.schemeSpecificPart ?: ""

val waitingContactName by produceState(
    initialValue = "",
    key1 = waitingNumber
) {
    value = withContext(Dispatchers.IO) {
        if (
            waitingNumber.isNotBlank() &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                val uri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(waitingNumber)
                )

                context.contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0) ?: ""
                    } else {
                        ""
                    }
                } ?: ""
            } catch (e: Exception) {
                ""
            }
        } else {
            ""
        }
    }
}

    val context = androidx.compose.ui.platform.LocalContext.current
    val isMuted = SNSActiveCall.isMuted.value
    val audioRoute = SNSActiveCall.audioRoute.value

    var showKeypad by remember { mutableStateOf(false) }
    var isOnHold by remember { mutableStateOf(false) }

    val number =
        call?.details?.handle?.schemeSpecificPart ?: "Unknown Number"
      
val context = LocalContext.current

val contactName by produceState(
    initialValue = "",
    key1 = number
) {
    value = withContext(Dispatchers.IO) {
        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                val uri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(number)
                )

                context.contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0) ?: ""
                    } else {
                        ""
                    }
                } ?: ""
            } catch (e: Exception) {
                ""
            }
        } else {
            ""
        }
    }
}

    val isIncoming = call?.state == Call.STATE_RINGING

    val callStatus = when (call?.state) {
        Call.STATE_RINGING -> "Incoming Call"
        Call.STATE_DIALING -> "Dialing..."
        Call.STATE_CONNECTING -> "Connecting..."
        Call.STATE_ACTIVE -> "Call Connected"
        Call.STATE_HOLDING -> "Call On Hold"
        Call.STATE_DISCONNECTED -> "Call Ended"
        else -> "Call"
    }
     
var elapsedSeconds by remember { mutableIntStateOf(0) }

LaunchedEffect(call?.state) {
    if (call?.state == Call.STATE_ACTIVE) {
        elapsedSeconds = 0
        while (true) {
            kotlinx.coroutines.delay(1000)
            elapsedSeconds++
        }
    } else {
        elapsedSeconds = 0
    }
}

val callDuration = String.format(
    "%02d:%02d",
    elapsedSeconds / 60,
    elapsedSeconds % 60
)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101010))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = callStatus,
            color = Color.White,
            fontSize = 23.sp
        )
        
if (call?.state == Call.STATE_ACTIVE) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = callDuration,
        color = Color(0xFF00E676),
        fontSize = 22.sp
    )
}

        Spacer(Modifier.height(20.dp))

        
Text(
    text = contactName.ifBlank { number },
    color = Color.White,
    fontSize = 27.sp
)

Text(
    text = number,
    color = Color.LightGray,
    fontSize = 16.sp
)


        Spacer(Modifier.height(30.dp))

        if (call == null) {
            Text("No active call", color = Color.LightGray)
        } else {
        
if (waitingCall != null) {
    Spacer(Modifier.height(20.dp))

    Text(
        "Incoming Second Call",
        color = Color(0xFF00E676),
        fontSize = 20.sp
    )

    Text(
        waitingContactName.ifBlank {
    waitingNumber.ifBlank { "Unknown Number" }
}
        color = Color.White,
        fontSize = 22.sp
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(onClick = {
            SNSInCallService.instance?.answerWaitingCall()
        }) {
            Text("Answer")
        }

        Button(
            onClick = {
                SNSInCallService.instance?.rejectWaitingCall()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Red
            )
        ) {
            Text("Reject")
        }
    }
}

if (otherCall != null && waitingCall == null) {
    Button(onClick = {
        SNSInCallService.instance?.switchCall()
    }) {
        Text("Switch Call")
    }
}

            if (isIncoming) {
                Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                    Button(
                        onClick = {
                            call?.answer(VideoProfile.STATE_AUDIO_ONLY)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF00A843)
                        )
                    ) {
                        Text("Answer")
                    }

                    Button(
                        onClick = { call?.disconnect() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red
                        )
                    ) {
                        Text("Reject")
                    }
                }
            } else {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(onClick = {
                        SNSInCallService.instance?.setSpeaker(
                            audioRoute != CallAudioState.ROUTE_SPEAKER
                        )
                    }) {
                        Text(
                            if (audioRoute == CallAudioState.ROUTE_SPEAKER)
                                "Speaker ON"
                            else "Speaker OFF"
                        )
                    }

                    Button(onClick = {
                        SNSInCallService.instance?.toggleMute(!isMuted)
                    }) {
                        Text(if (isMuted) "Unmute" else "Mute")
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(onClick = {
                        showKeypad = !showKeypad
                    }) {
                        Text(if (showKeypad) "Hide Keypad" else "Keypad")
                    }

                    Button(onClick = {
                        if (isOnHold) {
                            call?.unhold()
                        } else {
                            call?.hold()
                        }
                        isOnHold = !isOnHold
                    }) {
                        Text(if (isOnHold) "Resume" else "Hold")
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(onClick = {
                        SNSInCallService.instance?.setBluetooth()
                    }) {
                        Text("Bluetooth")
                    }

                    Button(onClick = {
    val intent = Intent(Intent.ACTION_DIAL).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}) {
    Text("Add Call")
                    }
                }

                if (showKeypad) {
                    Spacer(Modifier.height(18.dp))

                    val rows = listOf(
                        listOf('1', '2', '3'),
                        listOf('4', '5', '6'),
                        listOf('7', '8', '9'),
                        listOf('*', '0', '#')
                    )

                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEach { digit ->
                                Button(onClick = {
                                    call?.playDtmfTone(digit)
                                    Handler(Looper.getMainLooper()).postDelayed({
                                        call?.stopDtmfTone()
                                    }, 150)
                                }) {
                                    Text(
                                        digit.toString(),
                                        fontSize = 20.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(25.dp))

                Button(
                    onClick = { call?.disconnect() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    ),
                    modifier = Modifier.width(180.dp)
                ) {
                    Text("End Call")
                }
            }
        }
    }
}

private fun startDialer(intent: Intent) {
    // Add Call opens the phone dialer.
    // The user can enter another number there.
}
