package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80,
    background = SleekBg,
    surface = SleekBg,
    onBackground = SleekTextDark,
    onSurface = SleekTextDark
  )

private val LightColorScheme =
  lightColorScheme(
    primary = SleekPrimaryPurple,
    secondary = SleekAccentBrown,
    tertiary = SleekDeepPurple,
    background = SleekBg,
    surface = SleekCardWhite,
    onBackground = SleekTextDark,
    onSurface = SleekTextDark,
    outline = SleekCardBorder,
    outlineVariant = SleekGrayBarBorder,
    surfaceVariant = SleekGrayBarBg,
    onSurfaceVariant = SleekTextMuted
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Disabling dynamic colors to force consistent "Sleek Interface" branding
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
