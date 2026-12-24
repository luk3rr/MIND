/*
 * Filename: InkColors.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The colors of the ink on the pages. They are content, drawn over the white of a PDF page and saved with the mark, so
 * they do not change with the theme.
 */
object InkColors {
    /** `0xRRGGBB` of each color offered, the ones of the Rabiscador extension. */
    val offered = listOf(
        0x111111,
        0xE53935,
        0x1E63D6,
        0x2E7D32,
        0xFFE600,
        0xFF9800,
        0x8E24AA,
        0xFF4FA3,
        0x00BCD4,
    )

    private const val OPAQUE = 0xFF000000.toInt()

    fun of(rgb: Int, alpha: Float = 1f) = Color(rgb or OPAQUE).copy(alpha = alpha)

    /** A color of the whole circle of hues, with [light] from 0 (black) to 1 (full). */
    fun hue(degrees: Float, light: Float): Int {
        val color = Color.hsv(degrees.coerceIn(0f, HUES), 1f, light.coerceIn(0f, 1f))
        return (channel(color.red) shl RED) or (channel(color.green) shl GREEN) or channel(color.blue)
    }

    private fun channel(value: Float) = (value * CHANNEL).toInt()

    private const val HUES = 360f
    private const val CHANNEL = 255
    private const val RED = 16
    private const val GREEN = 8
}
