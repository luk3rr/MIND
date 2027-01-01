/*
 * Filename: OutlineRow.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.listing.plain

/** One line of the table of contents as it is shown; [index] is the position of the entry among all of them. */
internal data class OutlineRow(
    val index: Int,
    val entry: OutlineEntry,
    /** Whether entries hang under this one. */
    val hasChildren: Boolean,
    val open: Boolean,
    /** The stretches of the title that the search found. */
    val matches: List<IntRange> = emptyList(),
)

/** For each entry, the one it hangs under, or -1; the list is flat and the levels say who is inside whom. */
internal fun outlineParents(entries: List<OutlineEntry>): IntArray {
    val parents = IntArray(entries.size) { -1 }
    val above = ArrayDeque<Int>()
    entries.forEachIndexed { index, entry ->
        while (above.isNotEmpty() && entries[above.last()].level >= entry.level) above.removeLast()
        parents[index] = above.lastOrNull() ?: -1
        above.addLast(index)
    }
    return parents
}

/** The entries that have others under them, which are the ones that fold. */
internal fun outlineBranches(parents: IntArray): Set<Int> = parents.filterTo(mutableSetOf()) { it >= 0 }

/**
 * The lines to show. Without a search, everything but what is inside a [folded] entry; with one, what it finds and the
 * way down to it, whatever is folded.
 */
internal fun outlineRows(
    entries: List<OutlineEntry>,
    parents: IntArray,
    folded: Set<Int>,
    query: String,
): List<OutlineRow> {
    val branches = outlineBranches(parents)
    val needle = plain(query.trim())
    if (needle.isEmpty()) {
        val hidden = BooleanArray(entries.size)
        return entries.indices.mapNotNull { index ->
            val parent = parents[index]
            hidden[index] = parent >= 0 && (hidden[parent] || parent in folded)
            OutlineRow(index, entries[index], index in branches, index !in folded).takeUnless { hidden[index] }
        }
    }
    val found = entries.indices.associateWith { matchesOf(entries[it].title, needle) }.filterValues { it.isNotEmpty() }
    val shown = mutableSetOf<Int>()
    found.keys.forEach { match -> ancestry(parents, match).forEach { shown += it } }
    return shown.sorted().map {
        OutlineRow(it, entries[it], it in branches, open = true, matches = found[it].orEmpty())
    }
}

/** The entry that stands for [current] on screen: itself, or the closest one above it that is shown; -1 if none. */
internal fun shownEntry(rows: List<OutlineRow>, parents: IntArray, current: Int): Int {
    if (current < 0) return -1
    val shown = rows.mapTo(mutableSetOf()) { it.index }
    return ancestry(parents, current).firstOrNull { it in shown } ?: -1
}

private fun ancestry(parents: IntArray, index: Int) = generateSequence(index) { parents[it].takeIf { up -> up >= 0 } }

/** Where [needle], already plain, appears in [title], whatever the case and the accents of the title. */
internal fun matchesOf(title: String, needle: String): List<IntRange> {
    if (needle.isEmpty()) return emptyList()
    val flat = StringBuilder()
    // Which character of the title gave each one of the plain text.
    val source = mutableListOf<Int>()
    title.forEachIndexed { at, char ->
        for (part in plain(char.toString())) {
            flat.append(part)
            source += at
        }
    }
    return generateSequence(flat.indexOf(needle).takeIf { it >= 0 }) { last ->
        flat.indexOf(needle, last + needle.length).takeIf { it >= 0 }
    }.map { at ->
        var end = source[at + needle.length - 1]
        // The mark of an accent written after its letter goes with it.
        while (end + 1 < title.length && plain(title[end + 1].toString()).isEmpty()) end++
        source[at]..end
    }.toList()
}
