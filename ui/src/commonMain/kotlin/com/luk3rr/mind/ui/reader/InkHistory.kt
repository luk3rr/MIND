/*
 * Filename: InkHistory.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

import com.luk3rr.mind.core.ink.InkMark

/**
 * One thing done to the marks: how they were [before] and how they are [after]. A mark that did not exist, or that
 * was erased, is one with `deleted` set, so applying either list is all there is to undo or redo.
 */
data class InkChange(val before: List<InkMark>, val after: List<InkMark>)

/** What was done to the marks of the open document, to take it back and do it again. */
class InkHistory {
    private val done = ArrayDeque<InkChange>()
    private val undone = ArrayDeque<InkChange>()

    val canUndo: Boolean get() = done.isNotEmpty()
    val canRedo: Boolean get() = undone.isNotEmpty()

    fun record(change: InkChange) {
        done.addLast(change)
        undone.clear()
    }

    /** The marks as they must be again to take back the last change; `null` when there is none. */
    fun undo(): List<InkMark>? = done.removeLastOrNull()?.also(undone::addLast)?.before

    fun redo(): List<InkMark>? = undone.removeLastOrNull()?.also(done::addLast)?.after
}
