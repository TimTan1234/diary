package com.example.diary.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = InkColor,
    onPrimary = PaperBackground,
    secondary = SepiaAccent,
    onSecondary = PaperBackground,
    background = PaperBackground,
    onBackground = InkColor,
    surface = PaperBackground,
    onSurface = InkColor,
    surfaceVariant = LightSepia,
    onSurfaceVariant = SepiaAccent
)

@Composable
fun DiaryTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = LightColorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
        }
    }

    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = DiaryTypography,
        content = content
    )
}
