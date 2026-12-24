/*
 * Filename: InkSettings.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.ink.InkKind
import com.luk3rr.mind.ui.app.SessionMemory

/** What the pen does in the writing mode. */
enum class InkTool(val kind: InkKind?) {
    PEN(InkKind.PEN),
    HIGHLIGHTER(InkKind.HIGHLIGHTER),
    RECTANGLE(InkKind.RECTANGLE),
    ELLIPSE(InkKind.ELLIPSE),
    TRIANGLE(InkKind.TRIANGLE),
    ERASER(null),
    SELECT(null),
}

/** The pen, the highlighter and the shapes each keep their own look. */
enum class InkStyleGroup { PEN, HIGHLIGHTER, SHAPE }

/** [color] is `0xRRGGBB`; [width] and [glow] are in points of the page, [alpha] from 0 to 1. */
data class InkStyle(val color: Int, val width: Float, val alpha: Float, val glow: Float)

val INK_WIDTHS = 1f..40f
val INK_ALPHAS = 0.1f..1f
val INK_GLOWS = 0f..30f
val INK_SECONDS = 1..15

private val DEFAULTS = mapOf(
    InkStyleGroup.PEN to InkStyle(0x1E63D6, 2f, 1f, 0f),
    InkStyleGroup.HIGHLIGHTER to InkStyle(0xFFE600, 14f, 0.4f, 0f),
    InkStyleGroup.SHAPE to InkStyle(0xE53935, 2f, 1f, 0f),
)

private const val TOOL = "ink-tool"
private const val TEMPORARY = "ink-temporary"
private const val SECONDS = "ink-seconds"
private const val DEFAULT_SECONDS = 3
private const val STYLE_FIELDS = 4
private const val ALPHA_FIELD = 2
private const val GLOW_FIELD = 3

fun InkTool.styleGroup(): InkStyleGroup = when (this) {
    InkTool.HIGHLIGHTER -> InkStyleGroup.HIGHLIGHTER
    InkTool.RECTANGLE, InkTool.ELLIPSE, InkTool.TRIANGLE -> InkStyleGroup.SHAPE
    else -> InkStyleGroup.PEN
}

/** The tool, the looks and the temporary ink, kept on this device and shared by every reader. */
class InkSettings(private val memory: SessionMemory? = null) {
    private var chosen by mutableStateOf(
        InkTool.entries.firstOrNull { it.name == memory?.preference(TOOL) } ?: InkTool.PEN,
    )
    private var fading by mutableStateOf(memory?.preference(TEMPORARY) == "true")
    private var fadeAfter by mutableStateOf(
        memory?.preference(SECONDS)?.toIntOrNull()?.coerceIn(INK_SECONDS) ?: DEFAULT_SECONDS,
    )
    private val styles = mutableStateMapOf<InkStyleGroup, InkStyle>().also { map ->
        InkStyleGroup.entries.forEach { map[it] = read(it) }
    }

    /** Counts the times drawings arrived from another device, for the open readers to read them again. */
    var arrivals by mutableStateOf(0)
        private set

    fun arrived() {
        arrivals += 1
    }

    var tool: InkTool
        get() = chosen
        set(value) {
            chosen = value
            memory?.savePreference(TOOL, value.name)
        }

    /** Whether what is drawn vanishes by itself. */
    var temporary: Boolean
        get() = fading
        set(value) {
            fading = value
            memory?.savePreference(TEMPORARY, value.toString())
        }

    var seconds: Int
        get() = fadeAfter
        set(value) {
            fadeAfter = value.coerceIn(INK_SECONDS)
            memory?.savePreference(SECONDS, fadeAfter.toString())
        }

    fun style(group: InkStyleGroup = tool.styleGroup()): InkStyle = styles.getValue(group)

    fun restyle(change: InkStyle.() -> InkStyle) {
        val group = tool.styleGroup()
        val style = style(group).change()
        styles[group] = style
        memory?.savePreference(key(group), "${style.color},${style.width},${style.alpha},${style.glow}")
    }

    private fun key(group: InkStyleGroup) = "ink-style-${group.name}"

    private fun read(group: InkStyleGroup): InkStyle {
        val fallback = DEFAULTS.getValue(group)
        val saved = memory?.preference(key(group))?.split(",")?.takeIf { it.size == STYLE_FIELDS }
            ?: return fallback
        return InkStyle(
            saved[0].toIntOrNull() ?: fallback.color,
            saved[1].toFloatOrNull()?.coerceIn(INK_WIDTHS) ?: fallback.width,
            saved[ALPHA_FIELD].toFloatOrNull()?.coerceIn(INK_ALPHAS) ?: fallback.alpha,
            saved[GLOW_FIELD].toFloatOrNull()?.coerceIn(INK_GLOWS) ?: fallback.glow,
        )
    }
}
