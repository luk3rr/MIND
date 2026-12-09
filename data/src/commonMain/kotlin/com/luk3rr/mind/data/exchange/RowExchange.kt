/*
 * Filename: RowExchange.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.CLOCK_TOLERANCE_MS
import com.luk3rr.mind.core.sync.CachedOriginal
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.LogHead
import com.luk3rr.mind.core.sync.LogPosition
import com.luk3rr.mind.core.sync.LostRow
import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.core.sync.OriginalRow
import com.luk3rr.mind.core.sync.Restoration
import com.luk3rr.mind.core.sync.RestoreRefusal
import com.luk3rr.mind.core.sync.RowChange
import com.luk3rr.mind.core.sync.SyncJson
import com.luk3rr.mind.data.ChangeWriter
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run
import com.luk3rr.mind.data.writeTime
import kotlinx.serialization.json.JsonObject

/**
 * The exchange of changes of one database: what it has to tell a peer, and the merge of what a peer tells. Every
 * operation is one transaction of [driver], which must be a connection that may write. [writer] says who writes
 * here and when; [keepCopy] keeps the database as it is, under a name made from the time it is given.
 */
@Suppress("TooManyFunctions") // one function per operation of the log of changes
internal class RowExchange(
    private val driver: SqlDriver,
    private val rules: List<EntityRules>,
    private val writer: ChangeWriter,
    private val keepCopy: (String) -> Unit = {},
) : ChangeLog {
    private val links = Links(driver)
    private val tables = rules.map { RowTable(driver, it, links) }.associateBy { it.rules.table }
    private val log = SyncLog(driver, writer.device)
    private val transacter = object : TransacterImpl(driver) {}

    private fun <T> transaction(block: () -> T): T = transacter.transactionWithResult {
        driver.run("UPDATE writer SET device = ?, now_ms = ?", listOf(writer.device, writer.nowMs()))
        block()
    }

    override fun head(): LogHead = transaction { log.head() }

    /**
     * Makes a database that has just arrived as a whole copy of the log at [source] a log of its own: it already has
     * everything up to there, and says so to the peer, which then does not ask for it back.
     */
    fun adopt(source: LogPosition) = transaction {
        log.renew(born = source)
        log.remember(source.logId, Cursor(received = source.seq, seen = log.head().lastSeq))
    }

    fun cursor(peerLog: String): Cursor? = transaction { log.cursor(peerLog) }

    override fun resume(peer: LogHead): Long? = transaction {
        val mine = log.head()
        val known = log.cursor(peer.logId)
        // A peer that began as a copy of this database has what it was copied with.
        val born = peer.born?.takeIf { it.logId == mine.logId && it.seq <= mine.lastSeq }?.seq
        when {
            known != null && known.received != Cursor.NOTHING ->
                known.received.takeIf { it >= 0 && it <= peer.lastSeq }

            born != null && born <= peer.lastSeq -> born.also {
                log.remember(peer.logId, Cursor(received = it, seen = maxOf(it, known?.seen ?: 0)))
            }

            else -> null
        }
    }

    override fun noteSeen(peerLog: String, upTo: Long) = transaction {
        val known = log.cursor(peerLog) ?: Cursor(received = Cursor.NOTHING, seen = 0)
        log.remember(peerLog, known.copy(seen = maxOf(known.seen, upTo)))
    }

    override fun export(since: Long?, peerWriter: String): ChangeBatch = transaction {
        val head = log.head()
        val rows = tables.values.flatMap { table ->
            if (since == null) table.all() else table.changedSince(since, peerWriter)
        }
        ChangeBatch(head.logId, since, head.lastSeq, rows.map { it.change })
    }

    override fun pending(peer: LogHead): Boolean =
        export(cursor(peer.logId)?.seen ?: 0, peer.writer).changes.isNotEmpty()

    /** Whether applying [batch] may replace or delete something this copy already has. */
    fun touchesExisting(batch: ChangeBatch): Boolean = transaction {
        batch.changes.any { change ->
            val here = tables.getValue(change.entity).find(change.uid)
            here != null && here.change.values != change.values
        }
    }

    override fun merge(batch: ChangeBatch): Merged {
        if (touchesExisting(batch)) keepCopy(transaction { driver.writeTime() })
        return try {
            transaction {
                log.head()
                val seen = log.cursor(batch.logId)?.seen ?: 0
                BatchMerge(driver, tables, seen).apply(batch)
                    .also { log.remember(batch.logId, Cursor(batch.upTo, seen)) }
            }
        } catch (waiting: Incomplete) {
            transaction { log.forget(batch.logId) }
            Merged.Waiting(waiting.rows)
        }
    }

    override fun empty(peerLogs: List<String>) = transaction {
        val seenByAll = peerLogs.minOfOrNull { log.cursor(it)?.seen ?: 0 } ?: 0
        // Only a workspace has the large texts that are emptied.
        if (seenByAll > 0 && rules === WORKSPACE_RULES) driver.emptyDeletedText(seenByAll)
    }

    override fun lost(limit: Int): List<LostRow> = transaction {
        driver.rows(
            "SELECT entity, uid, values_json, stamp, device, replaced_at FROM sync_discarded " +
                "ORDER BY replaced_at DESC, id DESC LIMIT ?",
            listOf(limit),
        ) {
            with(Columns(it)) {
                val entity = checkNotNull(text())
                val uid = checkNotNull(text())
                val values = SyncJson.parseToJsonElement(checkNotNull(text())) as JsonObject
                val version = RowChange(entity, uid, checkNotNull(long()), checkNotNull(text()), values)
                LostRow(version, checkNotNull(long()), tables[entity]?.find(uid)?.change)
            }
        }
    }

    private class Discarded(val id: Long, val version: RowChange)

    private fun discarded(entity: String, uid: String, replacedAtMs: Long): Discarded? = driver.rows(
        "SELECT id, values_json, stamp, device FROM sync_discarded WHERE entity = ? AND uid = ? AND replaced_at = ?",
        listOf(entity, uid, replacedAtMs),
    ) {
        with(Columns(it)) {
            val id = checkNotNull(long())
            val values = SyncJson.parseToJsonElement(checkNotNull(text())) as JsonObject
            Discarded(id, RowChange(entity, uid, checkNotNull(long()), checkNotNull(text()), values))
        }
    }.firstOrNull()

    /** Why [version] cannot be written over [here] as it is, or `null` when it can. */
    private fun refusal(version: RowChange, here: StoredRow?): Restoration.Refused? {
        val table = tables.getValue(version.entity)
        val deleted = here?.change?.values?.get("deleted_at")?.text() != null
        return when {
            table.rules.deleteWins && deleted -> Restoration.Refused(RestoreRefusal.DELETED)
            else -> parentGone(version, table) ?: nameRefusal(version)
        }
    }

    /** The refusal for a version whose name is another live row's, if it is. */
    private fun nameRefusal(version: RowChange): Restoration.Refused? {
        if (version.values["deleted_at"]?.text() != null) return null
        val named = NAMED_TABLES.firstOrNull { it.table == version.entity } ?: return null
        val name = version.values["name"]?.text() ?: return null
        return Restoration.Refused(RestoreRefusal.NAME_TAKEN, name).takeIf { nameTaken(named, version, name) }
    }

    /** The row that the version points to, if it is deleted or not here. */
    private fun parentGone(version: RowChange, table: RowTable): Restoration.Refused? {
        val parents = table.rules.columns.mapNotNull { column ->
            val parent = (column.kind as? Kind.Ref)?.entity ?: TEXT_PARENTS[version.entity to column.name]
            val uid = version.values[column.name]?.text()?.takeIf { it.isNotEmpty() }
            if (parent == null || uid == null) null else parent to uid
        }
        return parents.firstNotNullOfOrNull { (entity, uid) ->
            val row = tables[entity]?.find(uid)?.change
            val live = row != null && row.values["deleted_at"]?.text() == null
            if (live) null else Restoration.Refused(RestoreRefusal.PARENT, row?.let { nameOfRow(it) })
        }
    }

    private fun nameOfRow(row: RowChange) = (row.values["name"] ?: row.values["title"])?.text()

    private fun nameTaken(named: NamedTable, version: RowChange, name: String): Boolean = driver.rows(
        "SELECT 1 FROM ${named.table} WHERE deleted_at IS NULL AND uid != ? AND lower(name) = lower(?)",
        listOf(version.uid, name),
    ) { 1 }.isNotEmpty()

    override fun restore(entity: String, uid: String, replacedAtMs: Long): Restoration {
        val table = tables[entity]
        val early = transaction {
            val lost = discarded(entity, uid, replacedAtMs)
            when {
                table == null || lost == null -> Restoration.Refused(RestoreRefusal.GONE)
                else -> refusal(lost.version, table.find(uid))
            }
        }
        if (early != null) return early
        keepCopy(transaction { driver.writeTime() })
        return transaction {
            val lost = checkNotNull(discarded(entity, uid, replacedAtMs))
            val here = checkNotNull(table).find(uid)
            refusal(lost.version, here) ?: run {
                // What is valid now is set aside, and the version that lost is written as a change made now, here.
                if (here != null) setAside(here.change)
                check(table.write(lost.version, here)) { "a version whose parents are live must be writable" }
                driver.run("DELETE FROM sync_discarded WHERE id = ?", listOf(lost.id))
                Restoration.Done
            }
        }
    }

    /** Keeps the version of a row that is about to be replaced, as a version that lost. */
    private fun setAside(current: RowChange) = driver.run(
        "INSERT INTO sync_discarded (entity, uid, values_json, stamp, device, replaced_at) " +
            "VALUES (?, ?, ?, ?, ?, (SELECT now_ms FROM writer))",
        listOf(current.entity, current.uid, current.values.toString(), current.stamp, current.device),
    )

    override fun repairClock() = transaction {
        val limit = writer.nowMs() + CLOCK_TOLERANCE_MS
        driver.run("UPDATE change SET stamp = (SELECT now_ms FROM writer) WHERE stamp > ?", listOf(limit))
        driver.run(
            "UPDATE writer SET last_stamp = max(now_ms, (SELECT coalesce(max(stamp), 0) FROM change)) " +
                "WHERE last_stamp > ?",
            listOf(limit),
        )
    }

    private val hasMaterials = "material" in tables

    override fun originals(): List<OriginalRow> = if (hasMaterials) {
        transaction {
            driver.originalRows()
        }
    } else {
        emptyList()
    }

    override fun setOriginal(uid: String, storedPath: String, sha256: String, size: Long): Boolean =
        hasMaterials && transaction { driver.setOriginal(uid, storedPath, sha256, size) }

    override fun cachedOriginals(): Map<String, CachedOriginal> =
        if (hasMaterials) transaction { driver.cachedOriginals() } else emptyMap()

    override fun cacheOriginal(original: CachedOriginal) {
        if (hasMaterials) transaction { driver.cacheOriginal(original) }
    }
}

/** The columns that hold the identifier of another row as plain text, in the databases where no foreign key exists. */
private val TEXT_PARENTS = mapOf(
    ("task" to "subject_uid") to "subject",
    ("task" to "lane_uid") to "lane",
    ("task" to "parent_uid") to "task",
)
