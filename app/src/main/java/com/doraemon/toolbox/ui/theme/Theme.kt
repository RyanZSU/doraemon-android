package com.doraemon.toolbox.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Mirrors the mini program palette (app.wxss / index.wxss).
val BrandPrimary = Color(0xFF1E6FFF)
val BrandPrimaryLight = Color(0xFF63B3FF)
val AppBackground = Color(0xFFF4F7FC)
val HeadingColor = Color(0xFF17233D)
val BodyColor = Color(0xFF1F2329)
val MutedColor = Color(0xFF8A93A6)
val CardBackground = Color(0xFFFFFFFF)
val ErrorColor = Color(0xFFD64550)
val SuccessColor = Color(0xFF21A675)
val DividerColor = Color(0xFFF0F2F6)

private val LightColors = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F1FF),
    onPrimaryContainer = BrandPrimary,
    secondary = BrandPrimaryLight,
    background = AppBackground,
    onBackground = BodyColor,
    surface = CardBackground,
    onSurface = HeadingColor,
    error = ErrorColor,
)

@Composable
fun DoraemonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content,
    )
}