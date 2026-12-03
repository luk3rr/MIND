/*
 * Filename: MindTheme.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

private val dark =
    darkColorScheme(
        primary = Color(0xFFBD93F9),
        onPrimary = Color(0xFF282A36),
        background = Color(0xFF1E1F29),
        onBackground = Color(0xFFF8F8F2),
        surface = Color(0xFF282A36),
        onSurface = Color(0xFFF8F8F2),
        surfaceVariant = Color(0xFF303243),
        onSurfaceVariant = Color(0xFFA4A9C3),
        outline = Color(0xFF44475A),
        error = Color(0xFFFF6E6E),
        secondaryContainer = Color(0xFF44337A),
        onSecondaryContainer = Color(0xFFF8F8F2),
    )

private val light =
    lightColorScheme(
        primary = Color(0xFF6F42C1),
        onPrimary = Color(0xFFFFFFFF),
        background = Color(0xFFF3F5F7),
        onBackground = Color(0xFF1F2328),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1F2328),
        surfaceVariant = Color(0xFFEEF1F4),
        // Cards, menus and dialogs: white like the panels of the Electron app, not the tint of the default palette.
        surfaceContainerLow = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFFFFFFF),
        surfaceContainerHighest = Color(0xFFFFFFFF),
        onSurfaceVariant = Color(0xFF5B6472),
        outline = Color(0xFFD8DDE3),
        error = Color(0xFFC62828),
        secondaryContainer = Color(0xFF5B3FA8),
        onSecondaryContainer = Color(0xFFFFFFFF),
    )

/** The colors of what frames the screens: the side menu and the status bar. */
data class FrameColors(val menu: Color, val menuInk: Color, val menuActive: Color, val bar: Color, val barInk: Color)

private val darkFrame = FrameColors(
    menu = Color(0xFF44337A),
    menuInk = Color(0xFFF8F8F2),
    menuActive = Color(0x2EFFFFFF),
    bar = Color(0xFF181920),
    barInk = Color(0xFFB7BCD3),
)

private val lightFrame = darkFrame.copy(menu = Color(0xFF5B3FA8), menuInk = Color.White, menuActive = Color(0x38FFFFFF))

val LocalFrameColors = staticCompositionLocalOf { darkFrame }

private fun TextStyle.scaled(scale: Float) = copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)

/** The sizes of Material, all of them [scale] times as large. */
private fun typography(scale: Float): Typography = with(Typography()) {
    Typography(
        displayLarge.scaled(scale), displayMedium.scaled(scale), displaySmall.scaled(scale),
        headlineLarge.scaled(scale), headlineMedium.scaled(scale), headlineSmall.scaled(scale),
        titleLarge.scaled(scale), titleMedium.scaled(scale), titleSmall.scaled(scale),
        bodyLarge.scaled(scale), bodyMedium.scaled(scale), bodySmall.scaled(scale),
        labelLarge.scaled(scale), labelMedium.scaled(scale), labelSmall.scaled(scale),
    )
}

/** The theme of the app: its palette, dark or light, with the letters [textScale] times the size of Material. */
@Composable
fun MindTheme(darkTheme: Boolean = isSystemInDarkTheme(), textScale: Float = 1f, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFrameColors provides if (darkTheme) darkFrame else lightFrame) {
        MaterialTheme(
            colorScheme = if (darkTheme) dark else light,
            typography = remember(textScale) { typography(textScale) },
            content = content,
        )
    }
}
