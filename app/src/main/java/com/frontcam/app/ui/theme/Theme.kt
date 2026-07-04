package com.frontcam.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColors = darkColorScheme(
    primary = AccentYellow,
    onPrimary = SurfaceDark,
    background = SurfaceDark,
    onBackground = OnSurfaceLight,
    surface = SurfaceElevated,
    onSurface = OnSurfaceLight,
    error = DangerRed
)

@Composable
fun FrontCamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // App de câmera: sempre usa esquema escuro para não "queimar" a visão
    // nem interferir com a leitura do preview, independentemente do tema do sistema.
    MaterialTheme(
        colorScheme = DarkColors,
        typography = AppTypography,
        content = content
    )
}
