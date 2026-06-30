package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

val LocalThemeMode = compositionLocalOf { mutableStateOf(ThemeMode.SYSTEM) }

enum class ThemeMode {
    LIGHT, DARK, SYSTEM
}

val SleekDarkColorScheme = darkColorScheme(
    primary = Indigo500,
    onPrimary = Color.White,
    primaryContainer = Slate800,
    onPrimaryContainer = Indigo400,
    secondary = Emerald500,
    onSecondary = Color.White,
    secondaryContainer = Slate800,
    onSecondaryContainer = Emerald400,
    tertiary = Purple400,
    background = Slate950,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate400,
    outline = Slate700
)

val SleekLightColorScheme = lightColorScheme(
    primary = Indigo600,
    onPrimary = Color.White,
    primaryContainer = Indigo500,
    onPrimaryContainer = Color.White,
    secondary = Emerald600,
    onSecondary = Color.White,
    secondaryContainer = Emerald500,
    onSecondaryContainer = Color.White,
    tertiary = Purple500,
    background = Slate50,
    onBackground = Slate950,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate800,
    outline = Slate300
)

@Composable
fun MyApplicationTheme(
  content: @Composable () -> Unit,
) {
  val themeMode = LocalThemeMode.current.value
  val useDarkTheme = when (themeMode) {
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val colorScheme = if (useDarkTheme) {
      SleekDarkColorScheme
  } else {
      SleekLightColorScheme
  }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
