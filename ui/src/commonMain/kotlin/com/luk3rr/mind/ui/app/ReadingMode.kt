/*
 * Filename: ReadingMode.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.ui.controls.PanelWidth
import com.luk3rr.mind.ui.reader.InkSettings

private const val SCROLL = "reader-scroll"
private const val CONTINUOUS = "continuous"
private const val BY_PAGE = "page"
private const val PANEL = "reader-panel-width"

/**
 * How the person likes to scroll the PDFs: a page at a time or all of them one after the other. It is a preference of
 * the person, not of a file, so every reader (and every window) shares it, and it is kept in [memory] where there is
 * one.
 */
class ReadingMode(
    private val memory: SessionMemory? = null,
    initial: Boolean? = null,
    /** The choice for every PDF, when this one is of a single tab: it follows what is chosen here. */
    private val general: ReadingMode? = null,
    /** What the person draws with, which every reader shares as well. */
    val pens: InkSettings = general?.pens ?: InkSettings(memory),
    /** The letter and the colors of the books whose text flows, shared as well. */
    val letters: FlowingSettings = general?.letters ?: FlowingSettings(memory),
    /** How wide the side panel of the reader is, shared as well. */
    val panelWidth: PanelWidth = general?.panelWidth ?: PanelWidth(memory, PANEL),
) {
    var continuous by mutableStateOf(initial ?: (memory?.preference(SCROLL) == CONTINUOUS))
        private set

    /** Takes the way of reading a document was left with, without making it the person's choice for all of them. */
    fun restore(continuous: Boolean) {
        this.continuous = continuous
    }

    fun choose(continuous: Boolean) {
        this.continuous = continuous
        general?.choose(continuous)
        memory?.savePreference(SCROLL, if (continuous) CONTINUOUS else BY_PAGE)
    }
}
