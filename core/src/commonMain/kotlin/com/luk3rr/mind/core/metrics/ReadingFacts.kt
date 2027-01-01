/*
 * Filename: ReadingFacts.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.metrics

import com.luk3rr.mind.core.reading.PageRanges

/** A material of a workspace or a book of the catalog. */
sealed interface DocKey {
    data class Material(val workspaceId: Int, val materialId: Int) : DocKey

    data class Book(val uid: String) : DocKey
}

/** What is known of a document now. */
data class Document(
    val key: DocKey,
    val title: String,
    /** `pdf`, `text`, `epub`... */
    val format: String,
    /** The import state of a material; `null` for a book. */
    val status: String?,
    val pages: Int?,
    val lastPage: Int?,
    val read: Boolean,
    /** When it was marked as read; `null` when it is not, or when the mark is older than the dates of marks. */
    val readAt: String?,
) {
    /** Whether its pages are pages of the file, so that page counts and pace mean something. */
    val paged: Boolean get() = format == "pdf"
}

/** The pages of one document read on one study day, by every device. */
data class DayPages(val day: String, val doc: DocKey, val pages: PageRanges)

/** Seconds studied on one study day from one source; a book has no workspace. */
data class TimeSlice(val day: String, val source: String, val workspaceId: Int?, val doc: DocKey?, val seconds: Int)

data class WorkspaceFacts(val id: Int, val name: String, val archived: Boolean, val dailyGoalMinutes: Int)

/** Everything the study metrics are computed from, as it is now. */
data class ReadingFacts(
    val workspaces: List<WorkspaceFacts>,
    val documents: Map<DocKey, Document>,
    val pages: List<DayPages>,
    val time: List<TimeSlice>,
    /** The first study day with pages recorded; before it the pages read are unknown, not zero. */
    val trackingSince: String?,
    /** What could not be read, each with why. */
    val unavailable: List<String>,
)
