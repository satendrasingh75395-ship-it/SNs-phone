Kotlin

package com.sns.phone

import android.content.Intent
import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private const val PREFS_NAME = "sns_phone_settings"
private const val THEME_KEY = "theme_mode"

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferences = getSharedPreferences(
            PREFS_NAME,
            MODE_PRIVATE
        )

        setContent {
            var themeMode by remember {
                mutableStateOf(
                    preferences.getString(THEME_KEY, "System")
                        ?: "System"
                )
            }

            SNSPhoneApp(
                themeMode = themeMode,
                onThemeChange = { newTheme ->
                    themeMode = newTheme
                    preferences.edit()
                        .putString(THEME_KEY, newTheme)
                        .apply()
                },
                onCall = { number ->
                    val intent = Intent(
                        Intent.ACTION_DIAL,
                        Uri.parse("tel:$number")
                    )
                    startActivity(intent)
                }
            )
        }
    }
}

@Composable
fun SNSPhoneApp(
    themeMode: String,
    onThemeChange: (String) -> Unit,
    onCall: (String) -> Unit
) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()

    val darkMode = when (themeMode) {
        "Dark" -> true
        "Light" -> false
        else -> systemDark
    }

    val lightColors = lightColorScheme(
        primary = Color(0xFF00A843),
        onPrimary = Color.White,
        background = Color(0xFFF7F7F7),
        surface = Color.White,
        onSurface = Color(0xFF171717),
        secondaryContainer = Color(0xFFE5E5E5),
        onSecondaryContainer = Color(0xFF171717),
        outline = Color(0xFFBBBBBB)
    )

    val darkColors = darkColorScheme(
        primary = Color(0xFF00D65A),
        onPrimary = Color.Black,
        background = Color(0xFF000000),
        surface = Color(0xFF171717),
        onSurface = Color.White,
        secondaryContainer = Color(0xFF292929),
        onSecondaryContainer = Color.White,
        outline = Color(0xFF555555)
    )

    MaterialTheme(
        colorScheme = if (darkMode) darkColors else lightColors
    ) {
        PhoneMainScreen(
            themeMode = themeMode,
            onThemeChange = onThemeChange,
            onCall = onCall
        )
    }
}

@Composable
fun PhoneMainScreen(
    themeMode: String,
    onThemeChange: (String) -> Unit,
    onCall: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf("Keypad") }
    var phoneNumber by remember { mutableStateOf("") }

    val colors = MaterialTheme.colorScheme

    val tabs = listOf(
        "Keypad",
        "Recent",
        "Contacts",
        "Recording",
        "Settings"
    )

    val icons = listOf(
        Icons.Filled.Call,
        Icons.Filled.History,
        Icons.Filled.People,
        Icons.Filled.Mic,
        Icons.Filled.Settings
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 15.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                tabs.forEachIndexed { index, tab ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                selectedTab = tab
                            },
                        horizontalAlignment =
                            Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = icons[index],
                            contentDescription = tab,
                            tint = if (selectedTab == tab)
                                colors.primary else colors.onSurface,
                            modifier = Modifier.size(26.dp)
                        )

                        Spacer(Modifier.height(5.dp))

                        Text(
                            tab,
                            color = if (selectedTab == tab)
                                colors.primary else colors.onSurface,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.outline)

            when (selectedTab) {

                "Keypad" -> {

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment =
                            Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(30.dp))

                        Text(
                            "SNS Phone",
                            color = colors.onSurface,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(25.dp))

                        BasicTextField(
                            value = phoneNumber,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = colors.primary,
                                fontSize = 30.sp,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (phoneNumber.isEmpty()) {
                                        Text(
                                            "Enter number",
                                            color = colors.onSurface.copy(
                                                alpha = 0.5f
                                            ),
                                            fontSize = 20.sp
                                        )
                                    }
                                    inner()
                                }
                            }
                        )

                        Spacer(Modifier.height(25.dp))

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
                                            .padding(vertical = 7.dp)
                                            .size(85.dp),
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor =
                                                colors.secondaryContainer
                                        )
                                    ) {
                                        Text(
                                            key,
                                            color = colors.onSecondaryContainer,
                                            fontSize = 27.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(15.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.Center
                        ) {
                            Button(
                                onClick = {
                                    if (phoneNumber.isNotBlank()) {
                                        onCall(phoneNumber)
                                    }
                                },
                                modifier = Modifier.size(75.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF006B2B)
                                )
                            ) {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = "Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(Modifier.width(25.dp))

                            IconButton(
                                onClick = {
                                    phoneNumber = phoneNumber.dropLast(1)
                                }
                            ) {
                                Icon(
                                    Icons.Filled.Backspace,
                                    contentDescription = "Delete",
                                    tint = colors.onSurface
                                )
                            }
                        }

                        TextButton(
                            onClick = { phoneNumber = "" }
                        ) {
                            Text("Clear", color = colors.onSurface)
                        }
                    }
                }

                "Recent" -> PlaceholderPage(
                    "Recent Calls",
                    "Call History will be added here"
                )

                "Contacts" -> PlaceholderPage(
                    "Contacts",
                    "Phone Contacts will be added here"
                )

                "Recording" -> PlaceholderPage(
                    "Call Recording",
                    "Recording Manager will be added here"
                )

                "Settings" -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp)
                    ) {
                        Text(
                            "Settings",
                            color = colors.onSurface,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(25.dp))

                        Text(
                            "Appearance / Theme",
                            color = colors.primary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "Choose your preferred theme",
                            color = colors.onSurface
                        )

                        Spacer(Modifier.height(12.dp))

                        listOf(
                            "Light",
                            "Dark",
                            "System"
                        ).forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onThemeChange(option)
                                    }
                                    .padding(vertical = 13.dp),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = themeMode == option,
                                    onClick = {
                                        onThemeChange(option)
                                    }
                                )

                                Spacer(Modifier.width(12.dp))

                                Text(
                                    when (option) {
                                        "Light" -> "Light Mode"
                                        "Dark" -> "Dark Mode"
                                        else -> "System Default"
                                    },
                                    color = colors.onSurface,
                                    fontSize = 17.sp
                                )
                            }
                        }

                        HorizontalDivider(
                            color = colors.outline,
                            modifier = Modifier.padding(vertical = 15.dp)
                        )

                        Text(
                            "SNS Phone",
                            color = colors.onSurface,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "Version 1.0",
                            color = colors.onSurface.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaceholderPage(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(15.dp))

        Text(
            message,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
    }
}

