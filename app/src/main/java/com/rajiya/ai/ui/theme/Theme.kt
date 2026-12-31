package com.rajiya.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeepSpace = Color(0xFF060B14)
val CardNavy = Color(0xFF0E1726)
val CyanGlow = Color(0xFF00D4FF)
val BlueGlow = Color(0xFF3A7BFF)
val SoftText = Color(0xFFE6F1FF)
val MutedText = Color(0xFF8CA3C0)
val ErrorRed = Color(0xFFFF5C77)
val OkGreen = Color(0xFF2CE59B)

private val RajiyaColors = darkColorScheme(
    primary = CyanGlow,
    secondary = BlueGlow,
    background = DeepSpace,
    surface = CardNavy,
    onPrimary = DeepSpace,
    onBackground = SoftText,
    onSurface = SoftText
)

@Composable
fun RajiyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RajiyaColors,
        content = content
    )
}
