/*
 * Filename: FlowingBook.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.reader.PageColors
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.ui.theme.PageMarks
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

/** The widest page of a flowing book, in dp: a longer line tires the eyes. */
private const val WIDEST_PAGE = 720
private const val NARROWEST_PAGE = 120
private const val SHORTEST_PAGE = 160
private val PAGE_MARGIN = 16.dp

/** How long the size of the screen must hold still before the book is laid out again. */
private const val SETTLE_MS = 250L

private const val DEFAULT_LETTER = 16
internal val LETTER_SIZES = 10..28
internal const val LETTER_STEP = 2
private const val LETTER = "book-letter"
private const val PAGE_THEME = "book-page-theme"
private const val RGB = 0xFFFFFF

/** The colors of the pages of a flowing book: those of the app, or its own. */
internal enum class BookTheme(val label: String) { APP("Tema do app"), LIGHT("Clara"), DARK("Escura") }

/** The size of the letter and the colors of flowing books, choices of this device kept in [memory]. */
class FlowingSettings(private val memory: SessionMemory? = null) {
    var letter by mutableStateOf(
        memory?.preference(LETTER)?.toIntOrNull()?.coerceIn(LETTER_SIZES) ?: DEFAULT_LETTER,
    )
        private set

    internal var theme by mutableStateOf(
        BookTheme.entries.firstOrNull { it.name == memory?.preference(PAGE_THEME) } ?: BookTheme.APP,
    )
        private set

    fun resize(size: Int) {
        letter = size.coerceIn(LETTER_SIZES)
        memory?.savePreference(LETTER, letter.toString())
    }

    /** A step larger or smaller. */
    fun step(larger: Boolean) = resize(letter + if (larger) LETTER_STEP else -LETTER_STEP)

    /** As many times larger as [factor], to the nearest of the sizes there are. */
    fun scale(factor: Float) = resize((letter * factor / LETTER_STEP).roundToInt() * LETTER_STEP)

    fun reset() = resize(DEFAULT_LETTER)

    internal fun paint(chosen: BookTheme) {
        theme = chosen
        memory?.savePreference(PAGE_THEME, chosen.name)
    }
}

@Composable
private fun colorsOf(theme: BookTheme): PageColors {
    val (text, background) = when (theme) {
        BookTheme.APP -> MaterialTheme.colorScheme.onBackground to MaterialTheme.colorScheme.background
        BookTheme.LIGHT -> PageMarks.bookInk to PageMarks.bookPaper
        BookTheme.DARK -> PageMarks.bookPaper to PageMarks.bookInk
    }
    return PageColors(text.rgb(), background.rgb())
}

private fun Color.rgb() = toArgb() and RGB

/**
 * The area of the pages of a flowing book, which is laid out again when its size, the letter or the colors change;
 * [content] is what the area shows meanwhile. A PDF passes straight through.
 */
@Composable
internal fun ArrangedBook(
    model: ReaderModel,
    modifier: Modifier,
    content: @Composable BoxWithConstraintsScope.() -> Unit,
) {
    BoxWithConstraints(modifier) {
        if (model.flowing) {
            val width = min((maxWidth - PAGE_MARGIN).value.roundToInt(), WIDEST_PAGE).coerceAtLeast(NARROWEST_PAGE)
            val height = (maxHeight - PAGE_MARGIN).value.roundToInt().coerceAtLeast(SHORTEST_PAGE)
            val colors = colorsOf(model.letters.theme)
            val spec = ReflowSpec(width.toDouble(), height.toDouble(), model.letters.letter.toDouble(), colors)
            LaunchedEffect(model, spec) {
                if (model.info != null) delay(SETTLE_MS)
                model.arrange(spec)
            }
        }
        content()
    }
}
