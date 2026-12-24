



package com.sns.phone

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

data class EdgeSettings(
    val incoming: Boolean = true,
    val outgoing: Boolean = true,
    val callEnd: Boolean = true,
    val colorName: String = "White",
    val customHex: String = "#FFFFFF",
    val effect: String = "Samsung Flow",
    val speedMs: Int = 2200,
    val brightness: Float = 70f,
    val borderDp: Float = 5f,
    // 0 = Entire Call
    val durationSeconds: Int = 0
)

private fun edgePrefs(context: Context) =
    context.getSharedPreferences("sns_edge_lighting", Context.MODE_PRIVATE)

fun loadEdgeSettings(context: Context): EdgeSettings {
    val p = edgePrefs(context)
    return EdgeSettings(
        incoming = p.getBoolean("incoming", true),
        outgoing = p.getBoolean("outgoing", true),
        callEnd = p.getBoolean("callEnd", true),
        colorName = p.getString("colorName", "White") ?: "White",
        customHex = p.getString("customHex", "#FFFFFF") ?: "#FFFFFF",
        effect = p.getString("effect", "Samsung Flow") ?: "Samsung Flow",
        speedMs = p.getInt("speedMs", 2200),
        brightness = p.getFloat("brightness", 70f),
        borderDp = p.getFloat("borderDp", 5f),
        durationSeconds = p.getInt("durationSeconds", 0)
    )
}

fun saveEdgeSettings(context: Context, s: EdgeSettings) {
    edgePrefs(context).edit()
        .putBoolean("incoming", s.incoming)
        .putBoolean("outgoing", s.outgoing)
        .putBoolean("callEnd", s.callEnd)
        .putString("colorName", s.colorName)
        .putString("customHex", s.customHex)
        .putString("effect", s.effect)
        .putInt("speedMs", s.speedMs)
        .putFloat("brightness", s.brightness)
        .putFloat("borderDp", s.borderDp)
        .putInt("durationSeconds", s.durationSeconds)
        .apply()
}

private val edgeColorNames = listOf(
    "White", "Red", "Blue", "Green", "Purple",
    "Pink", "Yellow", "Orange", "Rainbow", "Custom"
)

private val edgeEffects = listOf(
    "Samsung Flow", "Running Border", "Pulse Glow",
    "Wave", "Blink", "Double Flow"
)

private fun selectedEdgeColor(s: EdgeSettings): Color {
    return when (s.colorName) {
        "Red" -> Color.Red
        "Blue" -> Color(0xFF2196F3)
        "Green" -> Color(0xFF00E676)
        "Purple" -> Color(0xFFB388FF)
        "Pink" -> Color(0xFFFF4081)
        "Yellow" -> Color.Yellow
        "Orange" -> Color(0xFFFF9100)
        "Custom" -> try {
            Color(android.graphics.Color.parseColor(s.customHex))
        } catch (_: Exception) {
            Color.White
        }
        else -> Color.White
    }
}

@Composable
fun EdgeLightingSettingsDialog(
    context: Context,
    current: EdgeSettings,
    onSave: (EdgeSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var settings by remember(current) { mutableStateOf(current) }
    var colorMenu by remember { mutableStateOf(false) }
    var effectMenu by remember { mutableStateOf(false) }
    var durationMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Edge Lighting Settings", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Screen Selection", fontWeight = FontWeight.Bold)

                EdgeSwitch("Incoming Call", settings.incoming) {
                    settings = settings.copy(incoming = it)
                }
                EdgeSwitch("Outgoing Call", settings.outgoing) {
                    settings = settings.copy(outgoing = it)
                }
                EdgeSwitch("Call End", settings.callEnd) {
                    settings = settings.copy(callEnd = it)
                }

                HorizontalDivider()

                Text("Light Color", fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { colorMenu = true }) {
                        Text(settings.colorName)
                    }
                    DropdownMenu(
                        expanded = colorMenu,
                        onDismissRequest = { colorMenu = false }
                    ) {
                        edgeColorNames.forEach { name ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = {
                                    settings = settings.copy(colorName = name)
                                    colorMenu = false
                                }
                            )
                        }
                    }
                }

                if (settings.colorName == "Custom") {
                    OutlinedTextField(
                        value = settings.customHex,
                        onValueChange = {
                            settings = settings.copy(customHex = it)
                        },
                        label = { Text("Custom HEX color") },
                        placeholder = { Text("#FFFFFF") },
                        singleLine = true
                    )
                }

                HorizontalDivider()

                Text("Light Effect", fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { effectMenu = true }) {
                        Text(settings.effect)
                    }
                    DropdownMenu(
                        expanded = effectMenu,
                        onDismissRequest = { effectMenu = false }
                    ) {
                        edgeEffects.forEach { name ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = {
                                    settings = settings.copy(effect = name)
                                    effectMenu = false
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()

                Text("Light Speed: ${settings.speedMs} ms")
                Slider(
                    value = settings.speedMs.toFloat(),
                    onValueChange = {
                        settings = settings.copy(speedMs = it.toInt())
                    },
                    valueRange = 500f..8000f
                )
                Text(
                    "कम = तेज लाइट, ज्यादा = धीमी लाइट",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("Brightness: ${settings.brightness.toInt()}%")
                Slider(
                    value = settings.brightness,
                    onValueChange = {
                        settings = settings.copy(brightness = it)
                    },
                    valueRange = 10f..100f
                )

                Text("Border Size: ${settings.borderDp.toInt()} dp")
                Slider(
                    value = settings.borderDp,
                    onValueChange = {
                        settings = settings.copy(borderDp = it)
                    },
                    valueRange = 2f..20f
                )

                HorizontalDivider()

                Text("Light Duration", fontWeight = FontWeight.Bold)
                Box {
                    OutlinedButton(onClick = { durationMenu = true }) {
                        Text(
                            if (settings.durationSeconds == 0)
                                "Entire Call"
                            else
                                "${settings.durationSeconds} seconds"
                        )
                    }
                    DropdownMenu(
                        expanded = durationMenu,
                        onDismissRequest = { durationMenu = false }
                    ) {
                        listOf(3, 5, 10, 30, 60, 0).forEach { seconds ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (seconds == 0) "Entire Call"
                                        else "$seconds seconds"
                                    )
                                },
                                onClick = {
                                    settings = settings.copy(
                                        durationSeconds = seconds
                                    )
                                    durationMenu = false
                                }
                            )
                        }
                    }
                }

                Text(
                    "Preview",
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(95.dp)
                        .background(Color(0xFF101820), RoundedCornerShape(12.dp))
                ) {
                    EdgeLightingOverlay(
                        settings = settings,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        "SNS PHONE",
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                TextButton(
                    onClick = {
                        settings = EdgeSettings()
                    }
                ) {
                    Text("Reset to Default")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    saveEdgeSettings(context, settings)
                    onSave(settings)
                }
            ) {
                Text("Save Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun EdgeSwitch(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun EdgeLightingOverlay(
    settings: EdgeSettings,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "edgeLight")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = settings.speedMs.coerceIn(500, 8000),
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "edgeRotation"
    )

    val baseColor = selectedEdgeColor(settings)
    val alpha = (settings.brightness / 100f).coerceIn(0.1f, 1f)
    val rainbow = settings.colorName == "Rainbow"

    Canvas(modifier = modifier.alpha(alpha)) {
        val strokeWidth = settings.borderDp.dp.toPx()
        val inset = strokeWidth / 2f + 3.dp.toPx()
        val rectSize = Size(
            (size.width - inset * 2).coerceAtLeast(1f),
            (size.height - inset * 2).coerceAtLeast(1f)
        )

        val colors = if (rainbow) {
            listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red
            )
        } else {
            listOf(
                Color.Transparent,
                baseColor.copy(alpha = 0.08f),
                baseColor,
                baseColor.copy(alpha = 0.15f),
                Color.Transparent
            )
        }

        val sweep = Brush.sweepGradient(
            colors = colors,
            center = center
        )

        val pulse = when (settings.effect) {
            "Pulse Glow" -> 0.45f + 0.55f *
                kotlin.math.abs(kotlin.math.sin(Math.toRadians(progress.toDouble()))).toFloat()
            "Blink" -> if ((progress.toInt() / 45) % 2 == 0) 1f else 0.12f
            else -> 1f
        }

        val brush = if (settings.effect == "Wave") {
            Brush.linearGradient(
                colors = colors,
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
        } else {
            sweep
        }

        val rotation = when (settings.effect) {
            "Running Border", "Samsung Flow", "Double Flow" -> progress
            "Wave" -> progress * 0.7f
            else -> 0f
        }

        drawContext.transform.rotate(
            degrees = rotation,
            pivot = center
        )

        drawRoundRect(
            brush = brush,
            topLeft = Offset(inset, inset),
            size = rectSize,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round
            ),
            alpha = pulse
        )

        if (settings.effect == "Double Flow") {
            drawRoundRect(
                brush = brush,
                topLeft = Offset(inset + 7.dp.toPx(), inset + 7.dp.toPx()),
                size = Size(
                    (rectSize.width - 14.dp.toPx()).coerceAtLeast(1f),
                    (rectSize.height - 14.dp.toPx()).coerceAtLeast(1f)
                ),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(17.dp.toPx()),
                style = Stroke(width = (strokeWidth * 0.55f).coerceAtLeast(1f)),
                alpha = pulse * 0.7f
            )
        }

        drawContext.transform.rotate(
            degrees = -rotation,
            pivot = center
        )
    }
}

/**
 * स्क्रीन बदलने पर duration दोबारा शुरू होता है।
 * durationSeconds = 0 होने पर लाइट पूरे कॉल तक रहती है।
 */
@Composable
fun rememberEdgeLightingVisible(
    screenKey: String,
    settings: EdgeSettings,
    enabled: Boolean
): Boolean {
    var visible by remember(screenKey) { mutableStateOf(enabled) }

    LaunchedEffect(screenKey, enabled, settings.durationSeconds) {
        visible = enabled
        if (enabled && settings.durationSeconds > 0) {
            delay(settings.durationSeconds * 1000L)
            visible = false
        }
    }

    return visible
}
