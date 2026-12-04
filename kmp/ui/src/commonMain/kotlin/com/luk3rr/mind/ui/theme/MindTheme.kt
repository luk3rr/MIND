/*
 * Filename: MindTheme.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.luk3rr.mind.ui.controls.TOUCH_TARGET

/** The palette in use; for what the roles of Material do not name, such as the frame and the status colors. */
val LocalPalette = staticCompositionLocalOf { Dracula }

/** How many times the sizes of the style guide the letters are; for the widths that have to hold them. */
val LocalTextScale = staticCompositionLocalOf { 1f }

/** Every role of Material comes from the palette, so none of the greys of the default theme shows through. */
private fun ColorScheme.from(p: Palette) = copy(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.raised,
    onPrimaryContainer = p.text,
    secondary = p.accent,
    onSecondary = p.onAccent,
    secondaryContainer = p.raised,
    onSecondaryContainer = p.text,
    tertiary = p.info,
    onTertiary = p.onAccent,
    background = p.background,
    onBackground = p.text,
    surface = p.panel,
    onSurface = p.text,
    surfaceVariant = p.raised,
    onSurfaceVariant = p.muted,
    surfaceTint = p.accent,
    outline = p.line,
    outlineVariant = p.line,
    error = p.danger,
    onError = p.onAccent,
    surfaceBright = p.raised,
    surfaceDim = p.frame,
    surfaceContainerLowest = p.frame,
    surfaceContainerLow = p.panel,
    surfaceContainer = p.panel,
    surfaceContainerHigh = p.panel,
    surfaceContainerHighest = p.raised,
)

private val dark = darkColorScheme().from(Dracula)
private val light = lightColorScheme().from(Alucard)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(Corners.control),
    small = RoundedCornerShape(Corners.control),
    medium = RoundedCornerShape(Corners.control),
    large = RoundedCornerShape(Corners.panel),
    extraLarge = RoundedCornerShape(Corners.dialog),
)

/** The theme of the app, with the letters [textScale] times the sizes of the style guide. */
@Composable
fun MindTheme(darkTheme: Boolean = isSystemInDarkTheme(), textScale: Float = 1f, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalPalette provides if (darkTheme) Dracula else Alucard,
        LocalTextScale provides textScale,
        LocalMinimumInteractiveComponentSize provides TOUCH_TARGET,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) dark else light,
            shapes = shapes,
            typography = remember(textScale) { typography(textScale) },
            content = content,
        )
    }
}
