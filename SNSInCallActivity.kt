
package com.sns.phone

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.Call
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.widget.Toast
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val CallBg = Color(0xFF101820)
private val CallCard = Color(0xFF202D38)
private val CallGreen = Color(0xFF13A66A)
private val CallBlue = Color(0xFF27A9E8)
private val CallRed = Color(0xFFE53945)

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

    var lastNumber by remember {
        mutableStateOf(SNSActiveCall.lastNumber.value)
    }

    var showKeypad by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var tagText by remember { mutableStateOf("") }

    val number =
        call?.details?.handle?.schemeSpecificPart
            ?: SNSActiveCall.lastNumber.value
            ?: lastNumber

    LaunchedEffect(number) {
        if (number.isNotBlank()) lastNumber = number
    }

    LaunchedEffect(callEnded) {
        if (callEnded) {
            delay(5000)
            onFinish()
        }
    }

    if (callEnded) {
        CallEndedScreen(
            context = context,
            number = lastNumber,
            onTag = { showTagDialog = true },
            onFinish = onFinish
        )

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
                    TextButton(
                        onClick = {
                            context.getSharedPreferences(
                                "sns_phone",
                                Context.MODE_PRIVATE
                            ).edit()
                                .putString("tag_$lastNumber", tagText)
                                .apply()

                            showTagDialog = false
                            Toast.makeText(
                                context,
                                "Tag saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showTagDialog = false }
                    ) { Text("Cancel") }
                }
            )
        }
        return
    }

    val ringing = callState == Call.STATE_RINGING
    val dialing =
        callState == Call.STATE_DIALING ||
        callState == Call.STATE_CONNECTING

    val holding = callState == Call.STATE_HOLDING
    val active = callState == Call.STATE_ACTIVE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CallBg)
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "SNS PHONE",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(55.dp))

            Box(
                modifier = Modifier
                    .size(105.dp)
                    .background(CallCard, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    (number.firstOrNull() ?: '?').toString(),
                    color = Color.White,
                    fontSize = 42.sp
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                number.ifBlank { "Unknown" },
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(12.dp))

            Text(
                when {
                    ringing -> "Incoming call"
                    dialing -> "Calling..."
                    holding -> "Call on hold"
                    active -> "Connected"
                    else -> "Connecting..."
                },
                color = Color.LightGray,
                fontSize = 17.sp
            )
        }

        if (showKeypad) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                listOf(
                    listOf('1', '2', '3'),
                    listOf('4', '5', '6'),
                    listOf('7', '8', '9'),
                    listOf('*', '0', '#')
                ).forEach { row ->
                    Row {
                        row.forEach { digit ->
                            TextButton(
                                onClick = {
                                    call?.let {
                                        SNSInCallService.instance
                                            ?.sendDtmf(it, digit)
                                    }
                                },
                                modifier = Modifier.size(65.dp)
                            ) {
                                Text(
                                    digit.toString(),
                                    color = Color.White,
                                    fontSize = 27.sp
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { showKeypad = false }
                ) {
                    Text("Hide keypad", color = Color.White)
                }
            }
        } else {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ActiveControl("Mute", SNSActiveCall.muted.value) {
                        SNSInCallService.instance?.mute(
                            !SNSActiveCall.muted.value
                        )
                    }

                    ActiveControl("Keypad", false) {
                        showKeypad = true
                    }

                    ActiveControl(
                        "Speaker",
                        SNSActiveCall.isSpeakerOn.value
                    ) {
                        SNSInCallService.instance?.speaker(
                            !SNSActiveCall.isSpeakerOn.value
                        )
                    }
                }

                Spacer(Modifier.height(25.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ActiveControl("Hold", holding) {
                        call?.let {
                            SNSInCallService.instance?.hold(it)
                        }
                    }

                    ActiveControl("Bluetooth", false) {
                        Toast.makeText(
                            context,
                            "Bluetooth audio is controlled by your phone",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    ActiveControl("Add call", false) {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL)
                            )
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "Cannot open dialer",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }

        if (ringing) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ActionCircle("Decline", CallRed) {
                    call?.let {
                        SNSInCallService.instance?.reject(it)
                    }
                }

                ActionCircle("Answer", CallGreen) {
                    call?.let {
                        SNSInCallService.instance?.answer(it)
                    }
                }
            }
        } else {
            ActionCircle("End call", CallRed) {
                call?.let {
                    SNSInCallService.instance?.endCall(it)
                }
            }
        }
    }
}

@Composable
private fun CallEndedScreen(
    context: Context,
    number: String,
    onTag: () -> Unit,
    onFinish: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(18.dp))

        Text(
            "Call ended",
            color = Color(0xFFB84B4B),
            fontSize = 18.sp
        )

        Spacer(Modifier.height(60.dp))

        Text(
            number.ifBlank { "Unknown" },
            color = Color(0xFF202020),
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            EndAction("Block") {
                try {
                    context.startActivity(
                        Intent("android.settings.MANAGE_BLOCKED_NUMBERS")
                    )
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        "Blocked numbers setting unavailable",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            EndAction("Add to Contacts") {
                try {
                    val intent = Intent(
                        Intent.ACTION_INSERT,
                        ContactsContract.Contacts.CONTENT_URI
                    ).apply {
                        type = ContactsContract.Contacts.CONTENT_TYPE
                        putExtra(
                            ContactsContract.Intents.Insert.PHONE,
                            number
                        )
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        "Cannot open contacts",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            EndAction("Add tag", onTag)
        }

        Spacer(Modifier.height(45.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            EndRoundButton(CallGreen, "Call") {
                startCall(context, number, false)
                onFinish()
            }

            EndRoundButton(CallBlue, "Message") {
                try {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_SENDTO,
                            Uri.fromParts("smsto", number, null)
                        )
                    )
                    onFinish()
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        "Cannot open messages",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            EndRoundButton(CallGreen, "Video") {
                startCall(context, number, true)
                onFinish()
            }
        }

        Spacer(Modifier.weight(1f))
    }
}

private fun startCall(
    context: Context,
    number: String,
    video: Boolean
) {
    if (number.isBlank()) return

    val hasPermission =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

    val intent = Intent(
        if (hasPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL,
        Uri.fromParts("tel", number, null)
    )

    if (video) {
        intent.putExtra(
            TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE,
            VideoProfile.STATE_BIDIRECTIONAL
        )
    }

    runCatching {
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(
            context,
            "Unable to start call",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
private fun EndAction(
    label: String,
    onClick: () -> Unit
) {
    TextButton(onClick = onClick) {
        Text(label, color = Color.DarkGray)
    }
}

@Composable
private fun EndRoundButton(
    color: Color,
    label: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier.size(65.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = color
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(label.take(1), color = Color.White, fontSize = 22.sp)
    }
}

@Composable
private fun ActiveControl(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier.size(62.dp),
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (active) CallGreen else CallCard
            ),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(label.take(1), color = Color.White, fontSize = 22.sp)
        }

        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun ActionCircle(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick,
            modifier = Modifier.size(70.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = color
            )
        ) {
            Text(
                if (label == "Answer") "☎" else "✕",
                color = Color.White,
                fontSize = 27.sp
            )
        }

        Text(label, color = Color.White)
    }
}

