/*
 * Filename: SyncLog.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.LogHead
import com.luk3rr.mind.core.sync.LogPosition
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run
import kotlin.random.Random

private const val LOG_ID_BYTES = 16

/** What this database remembers about the log of a peer; [received] is negative while there is nowhere to resume. */
internal data class Cursor(val received: Long, val seen: Long) {
    companion object {
        /** Nothing was applied from the peer yet. */
        const val NOTHING = -1L

        /** What came from the peer could not be applied: the next exchange compares the whole content. */
        const val WHOLE = -2L
    }
}

/** The identity of the log of this copy and what is remembered about the logs of the peers. */
internal class SyncLog(private val driver: SqlDriver, private val writer: String) {
    /** The log of this copy, giving it a new identity when the one stored was not made for this writer. */
    fun head(): LogHead {
        val stored = driver.rows("SELECT log_id, owner, born_log, born_seq FROM sync_log") {
            with(Columns(it)) {
                val log = checkNotNull(text())
                val owner = checkNotNull(text())
                val born = text()
                val at = long()
                owner to LogHead(log, owner, 0, born?.let { from -> LogPosition(from, at ?: 0) })
            }
        }.firstOrNull()?.takeIf { it.first == writer }?.second
        val head = stored ?: renew(born = null)
        val lastSeq = driver.rows("SELECT last_seq FROM writer") { checkNotNull(Columns(it).long()) }.first()
        return head.copy(lastSeq = lastSeq)
    }

    /** Gives the log a new identity and forgets the peers; [born] is where a received whole copy came from. */
    fun renew(born: LogPosition?): LogHead {
        val id = Random.nextBytes(LOG_ID_BYTES).toHexString()
        driver.run("DELETE FROM sync_peer")
        driver.run("DELETE FROM sync_discarded")
        driver.run(
            "INSERT OR REPLACE INTO sync_log (id, log_id, owner, born_log, born_seq) VALUES (1, ?, ?, ?, ?)",
            listOf(id, writer, born?.logId, born?.seq),
        )
        return LogHead(id, writer, 0, born)
    }

    fun cursor(peerLog: String): Cursor? =
        driver.rows("SELECT received, seen FROM sync_peer WHERE log_id = ?", listOf(peerLog)) {
            with(Columns(it)) { Cursor(checkNotNull(long()), checkNotNull(long())) }
        }.firstOrNull()

    fun remember(peerLog: String, cursor: Cursor) = driver.run(
        "INSERT OR REPLACE INTO sync_peer (log_id, received, seen) VALUES (?, ?, ?)",
        listOf(peerLog, cursor.received, cursor.seen),
    )

    /** The next exchange with the peer compares the whole content. */
    fun forget(peerLog: String) = remember(peerLog, Cursor(received = Cursor.WHOLE, seen = 0))
}
