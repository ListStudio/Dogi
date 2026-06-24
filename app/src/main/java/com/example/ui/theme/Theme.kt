package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val OffTubeColorScheme = darkColorScheme(
  primary = RedPrimary,
  onPrimary = Color.White,
  primaryContainer = RedDark,
  onPrimaryContainer = Color.White,
  secondary = DarkSurfaceVariant,
  onSecondary = OnDarkText,
  background = DarkBackground,
  onBackground = OnDarkText,
  surface = DarkSurface,
  onSurface = OnDarkText,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = OnDarkTextSecondary,
  error = Color(0xFFCF6679),
  onError = Color.Black
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = true, // Force Dark Theme for OFFTUBE as requested
  content: @Composable () -> Unit,
) {
  MaterialTheme(colorScheme = OffTubeColorScheme, typography = Typography, content = content)
}
