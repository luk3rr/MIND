/*
 * Filename: ink/InkService.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ink

import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.acervo.AcervoSession
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.InkRow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private val INK_JSON = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
}

/** Reads and writes the drawings, in the database of the workspace or of the catalog of books. */
internal class InkService(
    private val stores: OpenWorkspaces,
    private val books: AcervoSession,
    private val nowMs: Clock,
) {
    suspend fun load(document: InkDocument): Result<List<InkMark>> {
        val read = when (document) {
            is InkDocument.Material ->
                stores.reading(document.workspaceId) { Result.Ok(it.inkOf(document.materialId)) }

            is InkDocument.Book -> books.ink(document.uid)
        }
        return when (read) {
            is Result.Fail -> read
            is Result.Ok -> Result.Ok(read.data.filter { it.deletedAt == null }.mapNotNull(::markOf))
        }
    }

    suspend fun save(document: InkDocument, marks: List<InkMark>): Result<EmptyOutput> {
        if (marks.isEmpty()) return Result.Ok(EmptyOutput())
        val now = Iso.format(nowMs())
        val rows = marks.map { rowOf(it, now) }
        return when (document) {
            is InkDocument.Material -> stores.writing(document.workspaceId) { store ->
                store.write { saveInk(document.materialId, rows) }
                Result.Ok(EmptyOutput())
            }

            is InkDocument.Book -> when (val saved = books.changing { saveInk(document.uid, rows) }) {
                is Result.Fail -> saved
                is Result.Ok -> Result.Ok(EmptyOutput())
            }
        }
    }

    private fun rowOf(mark: InkMark, now: String) = InkRow(
        mark.uid,
        mark.page,
        INK_JSON.encodeToString(InkShape.serializer(), mark.shape),
        mark.createdAt,
        if (mark.deleted) now else null,
    )

    /** A mark written by a newer version that cannot be read here is left alone, not shown. */
    private fun markOf(row: InkRow): InkMark? = try {
        InkMark(row.uid, row.page, INK_JSON.decodeFromString(InkShape.serializer(), row.data), row.createdAt)
    } catch (@Suppress("SwallowedException") unreadable: SerializationException) {
        null
    } catch (@Suppress("SwallowedException") unreadable: IllegalArgumentException) {
        null
    }
}
