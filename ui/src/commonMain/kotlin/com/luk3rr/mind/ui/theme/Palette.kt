/*
 * Filename: Palette.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The colors of the app: Dracula in the dark theme and Alucard, its light variant, in the light one. Screens never
 * write a color of their own; see `docs/guides/style-guide.md`.
 */
data class Palette(
    /** The background of a screen. */
    val background: Color,
    /** Panels, cards, dialogs, menus and fields. */
    val panel: Color,
    /** The side menu, the tab bar and the status bar, behind the panels. */
    val frame: Color,
    /** What stands above the background: buttons and what is selected. */
    val raised: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    val highlight: Color,
)

val Dracula = Palette(
    background = Color(0xFF282A36),
    panel = Color(0xFF21222C),
    frame = Color(0xFF191A21),
    raised = Color(0xFF343746),
    line = Color(0xFF44475A),
    text = Color(0xFFF8F8F2),
    muted = Color(0xFFA7ABBE),
    accent = Color(0xFFBD93F9),
    onAccent = Color(0xFF21222C),
    success = Color(0xFF50FA7B),
    warning = Color(0xFFFFB86C),
    danger = Color(0xFFFF5555),
    info = Color(0xFF8BE9FD),
    highlight = Color(0xFFFF79C6),
)

val Alucard = Palette(
    background = Color(0xFFFFFBEB),
    panel = Color(0xFFF5F0DC),
    frame = Color(0xFFEBE6D1),
    raised = Color(0xFFFFFFFF),
    line = Color(0xFFD9D4C0),
    text = Color(0xFF1F1F1F),
    muted = Color(0xFF5F5A45),
    accent = Color(0xFF644AC9),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF14710A),
    warning = Color(0xFFA34D14),
    danger = Color(0xFFCB3A2A),
    info = Color(0xFF036A96),
    highlight = Color(0xFFA3144D),
)

/** What is marked on a page of a PDF: always over white paper, whatever the theme. */
object PageMarks {
    /** The ink and the paper of a flowing book read in colors of its own. */
    val bookInk = Color(0xFF121212)
    val bookPaper = Color(0xFFF7F5F0)

    val hit = Color(0x55FFC107)
    val currentHit = Color(0x88FF7A00)
    val cited = Color(0x5543A047)
    val selected = Color(0x443F8CFF)
}
