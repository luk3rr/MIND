/*
 * Filename: BookTime.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.time

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.acervo.AcervoSession
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookSessionRow
import com.luk3rr.mind.core.store.NewSession
import com.luk3rr.mind.core.store.SessionWriter

/** Writes the intervals of the timer in the catalog of books. */
private class BookSessionWriter(private val acervo: AcervoWriter, private val ids: IdSource) : SessionWriter {
    override fun insertSession(row: NewSession): Long {
        val id = acervo.insertSession(ids.newId(), checkNotNull(row.bookUid), row.startedAt, row.day)
        acervo.updateSession(id, row.endedAt, row.seconds)
        return id
    }

    override fun updateSession(id: Long, endedAt: String, seconds: Int) = acervo.updateSession(id, endedAt, seconds)
}

/**
 * The timer of the books of the catalog, which are read with or without a workspace, and what they left behind. There
 * is one for the whole app, and its intervals are kept in the catalog.
 */
internal class BookTime(
    private val session: AcervoSession,
    private val ids: IdSource,
    private val clock: Clock,
    tz: TzOffset,
) {
    val engine = TimeEngine(clock, tz)

    /** Runs one step of the timer in a transaction of the catalog. */
    suspend fun change(step: (SessionWriter) -> Unit): Result<Unit> =
        session.changing { step(BookSessionWriter(this, ids)) }

    /** The intervals of reading from [firstDay] on, the newest first; none when the catalog cannot be read. */
    suspend fun sessions(firstDay: String = ""): List<BookSessionRow> =
        (session.readingSessions(firstDay) as? Result.Ok)?.data.orEmpty()

    suspend fun edit(id: Long, endedAt: String, seconds: Int): Result<Unit> =
        session.changing { updateSession(id, endedAt, seconds) }

    suspend fun delete(id: Long): Result<Unit> = session.changing { deleteSession(id, Iso.format(clock())) }
}
