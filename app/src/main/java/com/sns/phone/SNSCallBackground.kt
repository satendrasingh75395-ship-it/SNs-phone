
package com.sns.phone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SNS_BG_PREF = "sns_call_background"
private const val SNS_PHOTO_URI = "photo_uri"
private const val SNS_VIDEO_URI = "video_uri"

@Composable
fun SNSCallBackgroundLayer() {

    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    var photoUri by remember {
        mutableStateOf(
            prefs.getString(SNS_PHOTO_URI, null)
        )
    }

    var videoUri by remember {
        mutableStateOf(
            prefs.getString(SNS_VIDEO_URI, null)
        )
    }

    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = photoUri
    ) {
        value = withContext(Dispatchers.IO) {
            try {
                photoUri?.let {
                    context.contentResolver
                        .openInputStream(Uri.parse(it))
                        ?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF183B65),
                        Color(0xFF7653A9),
                        Color(0xFFB45B91),
                        Color(0xFF253B62)
                    )
                )
            )
    ) {

        if (!videoUri.isNullOrBlank()) {

            val selectedVideo = Uri.parse(videoUri)

            key(videoUri) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(selectedVideo)

                            setOnPreparedListener { player ->
                                player.isLooping = true
                                start()
                            }
                        }
                    }
                )
            }

        } else if (bitmap != null) {

            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Call background photo",
                modifier = Modifier.fillMaxSize()
            )
        }

        // हल्की डार्क परत ताकि कॉल के बटन और नाम साफ दिखें।
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x44000000),
                            Color(0x22000000),
                            Color(0x66000000)
                        )
                    )
                )
        )
    }
}

@Composable
fun SNSCallBackgroundSettingsButton() {

    val context = LocalContext.current

    val prefs = remember {
        context.getSharedPreferences(
            SNS_BG_PREF,
            Context.MODE_PRIVATE
        )
    }

    var showSettings by remember {
        mutableStateOf(false)
    }

    val photoPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->

            if (uri != null) {
                try {
                    context.contentResolver
                        .takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                } catch (_: Exception) {
                }

                prefs.edit()
                    .putString(SNS_PHOTO_URI, uri.toString())
                    .remove(SNS_VIDEO_URI)
                    .apply()
            }
        }

    val videoPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->

            if (uri != null) {
                try {
                    context.contentResolver
                        .takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                } catch (_: Exception) {
                }

                prefs.edit()
                    .putString(SNS_VIDEO_URI, uri.toString())
                    .remove(SNS_PHOTO_URI)
                    .apply()
            }
        }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = 30.dp,
                end = 14.dp
            ),
        contentAlignment = Alignment.TopEnd
    ) {
        IconButton(
            onClick = {
                showSettings = true
            }
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = "Call background settings",
                tint = Color.White
            )
        }
    }

    if (showSettings) {

        AlertDialog(
            onDismissRequest = {
                showSettings = false
            },

            title = {
                Text("Call Screen Settings")
            },

            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    Text("Choose your call background")

                    Button(
                        onClick = {
                            showSettings = false
                            photoPicker.launch(
                                arrayOf("image/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Choose Photo")
                    }

                    Button(
                        onClick = {
                            showSettings = false
                            videoPicker.launch(
                                arrayOf("video/*")
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Choose Video")
                    }

                    OutlinedButton(
                        onClick = {
                            prefs.edit()
                                .remove(SNS_PHOTO_URI)
                                .remove(SNS_VIDEO_URI)
                                .apply()

                            showSettings = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Background")
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        showSettings = false
                    }
                ) {
                    Text("Close")
                }
            }
        )
    }
}


