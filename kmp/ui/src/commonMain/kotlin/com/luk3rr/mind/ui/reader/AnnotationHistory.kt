/*
 * Filename: AnnotationHistory.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.reader

/**
 * The ink on each page of a document, with an undo stack. Only in memory: persistence and the format of
 * the strokes belong to the reader intent. [S] is the stroke type, so the rules do not depend on the
 * platform that draws it.
 */
class AnnotationHistory<S : Any> {
    private sealed interface Action<S> {
        val page: Int

        data class Added<S>(override val page: Int, val stroke: S) : Action<S>

        /** The strokes removed from a page, each with the position it had, so undo restores the order. */
        data class Erased<S>(override val page: Int, val removed: List<Pair<Int, S>>) : Action<S>
    }

    private val pages = mutableMapOf<Int, List<S>>()
    private val undoStack = ArrayDeque<Action<S>>()

    /** The strokes of a page, oldest first. */
    fun strokes(page: Int): List<S> = pages[page].orEmpty()

    val canUndo: Boolean get() = undoStack.isNotEmpty()

    fun add(page: Int, stroke: S) {
        pages[page] = strokes(page) + stroke
        undoStack.addLast(Action.Added(page, stroke))
    }

    /** Removes the strokes that are on the page; one undo brings all of them back. */
    fun erase(page: Int, targets: Collection<S>) {
        val current = strokes(page)
        val removed = current.withIndex().filter { (_, stroke) -> stroke in targets }.map { it.index to it.value }
        if (removed.isEmpty()) return
        pages[page] = current.filter { it !in targets }
        undoStack.addLast(Action.Erased(page, removed))
    }

    /** Reverts the last drawing or erasing; false when there is nothing to undo. */
    fun undo(): Boolean {
        val action = undoStack.removeLastOrNull() ?: return false
        val current = strokes(action.page)
        pages[action.page] =
            when (action) {
                is Action.Added -> current.filter { it !== action.stroke }

                is Action.Erased -> current.toMutableList().also { list ->
                    action.removed.forEach { (index, stroke) -> list.add(index.coerceAtMost(list.size), stroke) }
                }
            }
        return true
    }
}
