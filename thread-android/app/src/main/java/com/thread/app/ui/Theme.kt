package com.thread.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2E4A62),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E2F0),
    onPrimaryContainer = Color(0xFF102233),
    secondary = Color(0xFF8A5A1F),
    secondaryContainer = Color(0xFFF6DDBA),
    onSecondaryContainer = Color(0xFF2C1A00),
    tertiary = Color(0xFF5B6B3A),
    tertiaryContainer = Color(0xFFDDE8C2),
    background = Color(0xFFFBF8F3),
    surface = Color(0xFFFBF8F3),
    surfaceVariant = Color(0xFFECE5DA),
    surfaceContainer = Color(0xFFF3EEE6),
    surfaceContainerHigh = Color(0xFFEDE7DE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9C8E3),
    onPrimary = Color(0xFF0F2A40),
    primaryContainer = Color(0xFF2E4A62),
    onPrimaryContainer = Color(0xFFD3E2F0),
    secondary = Color(0xFFE9BE85),
    secondaryContainer = Color(0xFF5E3E12),
    onSecondaryContainer = Color(0xFFF6DDBA),
    tertiary = Color(0xFFC1CCA6),
    tertiaryContainer = Color(0xFF414F25),
    background = Color(0xFF15130F),
    surface = Color(0xFF15130F),
    surfaceVariant = Color(0xFF3A352D),
    surfaceContainer = Color(0xFF211E19),
    surfaceContainerHigh = Color(0xFF2B2822),
)

@Composable
fun ThreadTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
