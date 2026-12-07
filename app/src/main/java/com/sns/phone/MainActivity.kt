package com.sns.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SNSPhoneApp(
                onCall = { number ->
                    val intent = Intent(
                        Intent.ACTION_DIAL,
                        Uri.parse("tel:$number")
                    )
                    startActivity(intent)
                },
                onMessage = { number ->
                    val intent = Intent(
                        Intent.ACTION_SENDTO,
                        Uri.parse("smsto:$number")
                    )
                    startActivity(intent)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SNSPhoneApp(
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf("Phone") }
    var phoneNumber by remember { mutableStateOf("") }

    MaterialTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "SNS Phone",
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    listOf(
                        "Phone",
                        "Contacts",
                        "History",
                        "Messages",
                        "Settings"
                    ).forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {},
                            label = { Text(tab, fontSize = 10.sp) }
                        )
                    }
                }
            }
        ) { padding ->

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                when (selectedTab) {

                    "Phone" -> {
                        Text(
                            "Dialer",
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(24.dp))

                        OutlinedTextField(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it },
                            label = { Text("Enter phone number") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(20.dp))

                        val keys = listOf(
                            listOf("1", "2", "3"),
                            listOf("4", "5", "6"),
                            listOf("7", "8", "9"),
                            listOf("*", "0", "#")
                        )

                        keys.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.SpaceEvenly
                            ) {
                                row.forEach { key ->
                                    Button(
                                        onClick = {
                                            phoneNumber += key
                                        },
                                        modifier = Modifier
                                            .padding(5.dp)
                                            .size(82.dp),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(key, fontSize = 24.sp)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (phoneNumber.isNotBlank()) {
                                        onCall(phoneNumber)
                                    }
                                }
                            ) {
                                Text("Call")
                            }

                            OutlinedButton(
                                onClick = {
                                    if (phoneNumber.isNotBlank()) {
                                        onMessage(phoneNumber)
                                    }
                                }
                            ) {
                                Text("Message")
                            }

                            OutlinedButton(
                                onClick = {
                                    phoneNumber = phoneNumber.dropLast(1)
                                }
                            ) {
                                Text("Delete")
                            }
                        }

                        TextButton(
                            onClick = { phoneNumber = "" }
                        ) {
                            Text("Clear")
                        }
                    }

                    "Contacts" -> {
                        PageTitle("Contacts")
                        Text("Contacts section will be connected next.")
                    }

                    "History" -> {
                        PageTitle("Call History")
                        Text("Incoming, outgoing and missed calls will be added next.")
                    }

                    "Messages" -> {
                        PageTitle("Messages")
                        Text("Inbox, sent messages and conversations will be added next.")
                    }

                    "Settings" -> {
                        PageTitle("Settings")
                        Text("Default Phone, Default SMS, SIM and app settings will be added next.")
                    }
                }
            }
        }
    }
}

@Composable
fun PageTitle(title: String) {
    Text(
        text = title,
        fontSize = 25.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(20.dp))
}
