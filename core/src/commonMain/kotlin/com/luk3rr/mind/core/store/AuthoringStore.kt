/*
 * Filename: store/AuthoringStore.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A chunk of a material, with the text that a quote is looked for in. */
data class PageChunk(val id: Int, val text: String)

/** An item made by hand, born approved. */
data class NewItem(
    val runId: Int,
    val kind: String,
    val subtype: String,
    val payloadJson: String,
    val topicId: Int?,
    val chunkId: Int?,
    val sourceTitle: String,
    val sourcePage: Int?,
    val quote: String,
    val origin: String,
    val at: String,
)

/** The reads of the items written by hand; the defaults are for stores that do not hold them. */
interface AuthoringReads {
    /** The chunks of a material on a page (`null` for the materials with no pages), in order. */
    suspend fun pageChunks(materialId: Int, page: Int?): List<PageChunk> = emptyList()

    /** The run that holds the items of [origin] and [materialId], or `null` when there is none yet. */
    suspend fun authoredRun(origin: String, materialId: Int?): Int? = null
}

/** The writes of the items written by hand, inside the transaction the store opens. */
interface AuthoringWriter {
    /** Creates the run that holds the items of [origin] and [materialId]; it is born finished. */
    fun insertAuthoredRun(origin: String, materialId: Int?, finishedAt: String): Int = error("not supported")

    /** Creates an item and returns its id. */
    fun insertItem(item: NewItem): Int = error("not supported")
}
