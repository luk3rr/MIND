/*
 * Filename: QrCode.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val QUIET_ZONE = 2

/** The dark and light squares of a QR code for [text]; the platform modules compute them. */
internal expect fun qrModules(text: String): List<List<Boolean>>

/** A QR code, black on white whatever the theme (scanners need the contrast), with the margin around it. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val modules = remember(text) { qrModules(text) }
    Canvas(modifier.size(size).testTag("qr-code")) {
        val count = modules.size + 2 * QUIET_ZONE
        val cell = this.size.width / count
        drawRect(Color.White)
        modules.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark ->
                if (dark) {
                    drawRect(
                        Color.Black,
                        Offset((x + QUIET_ZONE) * cell, (y + QUIET_ZONE) * cell),
                        Size(cell, cell),
                    )
                }
            }
        }
    }
}
