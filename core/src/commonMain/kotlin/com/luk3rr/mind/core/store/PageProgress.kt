/*
 * Filename: PageProgress.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/**
 * The pages one device read of a material on a study day, as `com.luk3rr.mind.core.reading.PageRanges` writes them.
 * Two devices give two rows for the same day, which are joined when they are read.
 */
data class PageProgressRow(val materialId: Int, val title: String, val day: String, val ranges: String)

/** The same for a book of the catalog. */
data class BookProgressRow(val bookUid: String, val title: String, val day: String, val ranges: String)

/** The seconds of one study day from one source, by material when the interval had one. */
data class StudyDayRow(val day: String, val source: String, val materialId: Int?, val seconds: Int)

interface PageProgressReads {
    /** The seconds of every study day, by source and material. */
    suspend fun studyDays(): List<StudyDayRow> = emptyList()

    /** When each material marked as read was marked, in epoch milliseconds; unknown dates are left out. */
    suspend fun readStamps(): Map<Int, Long> = emptyMap()

    /** What was read from [firstDay] on, by day and material. */
    suspend fun pageProgress(firstDay: String = ""): List<PageProgressRow> = emptyList()
}

interface PageProgressWriter {
    /** Adds [pages] to what this device read of a material on [day]. */
    fun addPages(materialId: Int, day: String, pages: IntRange) = Unit
}
