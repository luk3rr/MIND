/*
 * Filename: ListSlice.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.listing

import com.luk3rr.mind.core.text.withoutMarks

/** The marks that follow a letter in a decomposed text. */
private val COMBINING_MARKS = '\u0300'..'\u036f'
private val SPACES = Regex("""\s+""")

/** The text in lower case and without accents: how searches compare words and lists put names in order. */
fun plain(text: String) = withoutMarks(text).filterNot { it in COMBINING_MARKS }.lowercase()

/** The part of a list that one page shows. */
class ListSlice<T>(
    /** The items of this page. */
    val items: List<T>,
    /** Every item the search found, across the pages. */
    val matched: List<T>,
    val page: Int,
    val pageCount: Int,
    private val pageSize: Int,
) {
    /** The position, counted from 1, of the first item of the page among the ones found; 0 on an empty page. */
    val from: Int get() = if (items.isEmpty()) 0 else (page - 1) * pageSize + 1

    /** The position of the last item of the page; 0 on an empty page. */
    val to: Int get() = if (items.isEmpty()) 0 else from + items.size - 1
}

/** The items where every word of [query] is in what [text] says about them, ignoring case and accents. */
fun <T> matching(all: List<T>, query: String, text: (T) -> String): List<T> {
    val words = plain(query).split(SPACES).filter { it.isNotEmpty() }
    if (words.isEmpty()) return all
    return all.filter { item ->
        val where = plain(text(item))
        words.all { it in where }
    }
}

/**
 * Searches, as [matching] does, and pages a list held in memory. A [page] that no longer exists (the list got shorter)
 * becomes the nearest one that does.
 */
fun <T> sliceOf(all: List<T>, query: String, page: Int, pageSize: Int, text: (T) -> String): ListSlice<T> {
    require(pageSize >= 1) { "pageSize starts at 1" }
    val matched = matching(all, query, text)
    val pageCount = maxOf((matched.size + pageSize - 1) / pageSize, 1)
    val current = page.coerceIn(1, pageCount)
    return ListSlice(matched.drop((current - 1) * pageSize).take(pageSize), matched, current, pageCount, pageSize)
}
