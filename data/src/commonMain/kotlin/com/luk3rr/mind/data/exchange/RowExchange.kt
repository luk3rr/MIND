/*
 * Filename: RowExchange.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.LogHead
import com.luk3rr.mind.core.sync.LogPosition
import com.luk3rr.mind.data.ChangeWriter
import com.luk3rr.mind.data.run

/**
 * The exchange of changes of one database: what it has to tell a peer, and the merge of what a peer tells. Every
 * operation is one transaction of [driver], which must be a connection that may write. [writer] says who writes
 * here and when.
 */
internal class RowExchange(private val driver: SqlDriver, rules: List<EntityRules>, private val writer: ChangeWriter) {
    private val links = Links(driver)
    private val tables = rules.map { RowTable(driver, it, links) }.associateBy { it.rules.table }
    private val log = SyncLog(driver, writer.device)
    private val transacter = object : TransacterImpl(driver) {}

    private fun <T> transaction(block: () -> T): T = transacter.transactionWithResult {
        driver.run("UPDATE writer SET device = ?, now_ms = ?", listOf(writer.device, writer.nowMs()))
        block()
    }

    fun head(): LogHead = transaction { log.head() }

    /**
     * Makes a database that has just arrived as a whole copy of the log at [source] a log of its own: it already has
     * everything up to there, and says so to the peer, which then does not ask for it back.
     */
    fun adopt(source: LogPosition) = transaction {
        log.renew(born = source)
        log.remember(source.logId, Cursor(received = source.seq, seen = log.head().lastSeq))
    }

    fun cursor(peerLog: String): Cursor? = transaction { log.cursor(peerLog) }

    /** The next exchange with [peerLog] starts from the whole content again. */
    fun forget(peerLog: String) = transaction { log.forget(peerLog) }

    /** The peer of [peerLog] has our log up to [upTo]. */
    fun noteSeen(peerLog: String, upTo: Long) = transaction {
        val known = log.cursor(peerLog) ?: Cursor(received = Cursor.NOTHING, seen = 0)
        log.remember(peerLog, known.copy(seen = maxOf(known.seen, upTo)))
    }

    /**
     * What this copy has to tell the peer written by [peerWriter]: everything when [since] is `null`, else the changes
     * after that position that did not come from the peer itself.
     */
    fun export(since: Long?, peerWriter: String): ChangeBatch = transaction {
        val head = log.head()
        val rows = tables.values.flatMap { table ->
            if (since == null) table.all() else table.changedSince(since, peerWriter)
        }
        ChangeBatch(head.logId, since, head.lastSeq, rows.map { it.change })
    }

    /** Whether applying [batch] may replace or delete something this copy already has. */
    fun touchesExisting(batch: ChangeBatch): Boolean = transaction {
        batch.changes.any { change ->
            val here = tables.getValue(change.entity).find(change.uid)
            here != null && here.change.values != change.values
        }
    }

    /**
     * Merges [batch] into this database, whole or not at all, and remembers how far the log of the peer was read.
     * Applying a batch again changes nothing.
     */
    fun merge(batch: ChangeBatch): Merged = try {
        transaction {
            log.head()
            val seen = log.cursor(batch.logId)?.seen ?: 0
            BatchMerge(driver, tables, seen, writer.nowMs()).apply(batch)
                .also { log.remember(batch.logId, Cursor(batch.upTo, seen)) }
        }
    } catch (waiting: Incomplete) {
        forget(batch.logId)
        Merged.Waiting(waiting.rows)
    }
}
