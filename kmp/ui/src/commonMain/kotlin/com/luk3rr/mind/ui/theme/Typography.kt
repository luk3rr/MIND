/*
 * Filename: Typography.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private const val LEADING = 1.4f

private fun style(size: Float, scale: Float, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = (size * scale).sp, lineHeight = (size * scale * LEADING).sp, fontWeight = weight)

/** The sizes of the letters of the style guide, [scale] times as large. */
@Suppress("MagicNumber") // this is the table of sizes itself
internal fun typography(scale: Float): Typography {
    val strong = FontWeight.SemiBold
    val medium = FontWeight.Medium
    return Typography(
        displayLarge = style(48f, scale),
        displayMedium = style(38f, scale),
        displaySmall = style(30f, scale),
        headlineLarge = style(26f, scale, strong),
        headlineMedium = style(20f, scale, strong),
        headlineSmall = style(18f, scale, strong),
        titleLarge = style(17f, scale, strong),
        titleMedium = style(14.5f, scale, strong),
        titleSmall = style(13.5f, scale, strong),
        bodyLarge = style(14f, scale),
        bodyMedium = style(13.5f, scale),
        bodySmall = style(12.5f, scale),
        labelLarge = style(13.5f, scale, medium),
        labelMedium = style(12f, scale, medium),
        labelSmall = style(11f, scale, medium),
    )
}
