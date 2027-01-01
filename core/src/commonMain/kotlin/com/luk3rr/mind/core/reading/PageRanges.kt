/*
 * Filename: PageRanges.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reading

import com.luk3rr.mind.core.reader.reachedEnd

/** Moving further than this in one step is going somewhere, not reading the pages in between. */
const val MAX_READING_STEP = 5

/**
 * The pages read in one move from the page [before] (`null` when never read) to [page] of a document of [pages]: the
 * ones left behind, and the last one when the end is reached. Going back and jumping read nothing.
 */
fun pagesRead(before: Int?, page: Int, pages: Int?): IntRange? {
    if (before == null || before < 1 || page - before !in 1..MAX_READING_STEP) return null
    val last = if (reachedEnd(before, page, pages)) checkNotNull(pages) else page - 1
    return (before..last).takeUnless { it.isEmpty() }
}

/**
 * The pages read of a document on one study day, as ordered ranges that do not touch, so that a page counts once.
 * Written as `10-14,20`.
 */
class PageRanges private constructor(private val ranges: List<IntRange>) {
    val count: Int get() = ranges.sumOf { it.last - it.first + 1 }

    val first: Int? get() = ranges.firstOrNull()?.first

    val last: Int? get() = ranges.lastOrNull()?.last

    operator fun plus(range: IntRange): PageRanges = of(ranges + listOf(range))

    operator fun plus(other: PageRanges): PageRanges = of(ranges + other.ranges)

    override fun toString(): String =
        ranges.joinToString(",") { if (it.first == it.last) "${it.first}" else "${it.first}-${it.last}" }

    companion object {
        val NONE = PageRanges(emptyList())

        /** What [toString] wrote; a part that is not a range of pages is left out. */
        fun parse(text: String): PageRanges = of(
            text.split(',').mapNotNull { part ->
                val ends = part.split('-').map { it.trim().toIntOrNull() ?: return@mapNotNull null }
                (ends.first()..ends.last()).takeIf { ends.size <= 2 && ends.first() >= 1 && !it.isEmpty() }
            },
        )

        private fun of(ranges: List<IntRange>): PageRanges {
            val merged = mutableListOf<IntRange>()
            for (range in ranges.filterNot { it.isEmpty() }.sortedBy { it.first }) {
                val last = merged.lastOrNull()
                if (last != null && range.first <= last.last + 1) {
                    merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
                } else {
                    merged += range
                }
            }
            return PageRanges(merged)
        }
    }
}
