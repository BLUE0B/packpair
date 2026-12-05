package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class PackPairColors(
  val resourceAccent: Color,
  val resourceContainer: Color,
  val behaviorAccent: Color,
  val behaviorContainer: Color,
  val hairline: Color,
)

val LocalPackPairColors = staticCompositionLocalOf {
  PackPairColors(
    resourceAccent = ResourcePackAccentLight,
    resourceContainer = ResourcePackBgLight,
    behaviorAccent = BehaviorPackAccentLight,
    behaviorContainer = BehaviorPackBgLight,
    hairline = LightOutline,
  )
}

private val DarkColorScheme =
  darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = EmeraldOnPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldOnContainerDark,
    secondary = BehaviorPackAccentDark,
    secondaryContainer = BehaviorPackBgDark,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorDark,
    errorContainer = ErrorContainerDark,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = EmeraldOnPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = BehaviorPackAccentLight,
    secondaryContainer = BehaviorPackBgLight,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ErrorLight,
    errorContainer = ErrorContainerLight,
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val extendedColors =
    if (darkTheme) {
      PackPairColors(
        resourceAccent = ResourcePackAccentDark,
        resourceContainer = ResourcePackBgDark,
        behaviorAccent = BehaviorPackAccentDark,
        behaviorContainer = BehaviorPackBgDark,
        hairline = DarkOutline,
      )
    } else {
      PackPairColors(
        resourceAccent = ResourcePackAccentLight,
        resourceContainer = ResourcePackBgLight,
        behaviorAccent = BehaviorPackAccentLight,
        behaviorContainer = BehaviorPackBgLight,
        hairline = LightOutline,
      )
    }

  CompositionLocalProvider(LocalPackPairColors provides extendedColors) {
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
  }
}
