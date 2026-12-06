/*
 * Filename: BatchMerge.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.Applied
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.Effect
import com.luk3rr.mind.core.sync.LOST_PER_KIND
import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.core.sync.RowChange
import com.luk3rr.mind.data.run
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Thrown to undo the transaction of a batch that cannot be applied whole. */
internal class Incomplete(val rows: Int) : RuntimeException()

private class Step(val applied: Applied? = null, val discarded: Boolean = false, val waiting: Boolean = false)

/**
 * Applies one batch inside the transaction already open. [seen] is the position of this log the peer is known to
 * have: what was changed here after it did not see what arrives.
 */
internal class BatchMerge(
    private val driver: SqlDriver,
    /** The tables of the exchange, each after the ones its rows point to; the tables of names come first. */
    private val tables: Map<String, RowTable>,
    private val seen: Long,
) {
    private val named = NAMED_TABLES.filter { it.table in tables }.associateWith { NameJoins(driver, it) }
    private val applied = mutableListOf<Applied>()
    private var discarded = 0

    /** The two rows a row was joined into, here and elsewhere: the one that won and the one that lost. */
    private val split = mutableListOf<Triple<String, String, String>>()

    /** The rows as they were here before something of the batch touched them. */
    private val before = mutableMapOf<String, StoredRow>()

    fun apply(batch: ChangeBatch): Merged.Whole {
        val byEntity = batch.changes.groupBy { it.entity }
        require(byEntity.keys.all { it in tables }) { "unknown entity in the exchange: ${byEntity.keys}" }
        batch.changes.maxOfOrNull { it.stamp }?.let {
            driver.run("UPDATE writer SET last_stamp = max(last_stamp, ?)", listOf(it))
        }
        var rest = tables.keys.flatMap { byEntity[it].orEmpty() }
        if (named.isNotEmpty()) {
            named.forEach { (table, joins) -> releaseNames(table.table, joins, byEntity[table.table].orEmpty()) }
            named.forEach { (table, joins) ->
                applyAll(rest.filter { it.entity == table.table })
                split.filter { it.first == table.table }.forEach { (_, won, lost) -> joins.unite(lost, won) }
                joins.openRings()
                joins.repoint()
            }
            val stayed = named.mapKeys { it.key.column }.mapValues { it.value.stayed() }
            val names = named.keys.map { it.table }.toSet()
            rest = rest.filter { it.entity !in names }.map { it.pointingAt(stayed) }
        }
        applyAll(rest)
        return Merged.Whole(applied, discarded)
    }

    private fun releaseNames(name: String, joins: NameJoins, arriving: List<RowChange>) {
        val table = tables.getValue(name)
        val renamed = arriving.mapNotNull { change ->
            table.find(change.uid)?.takeIf {
                it.change.values["name"] != change.values["name"] && table.rules.compare(change, it.change) > 0
            }
        }
        renamed.forEach { before[it.change.uid] = it }
        joins.release(renamed.map { it.change.uid })
    }

    /** The row with what it names replaced by the one that stayed, when that was joined into another. */
    private fun RowChange.pointingAt(stayed: Map<String, Map<String, String>>): RowChange {
        val changed = stayed.mapNotNull { (column, kept) ->
            values[column]?.text()?.let(kept::get)?.let { column to JsonPrimitive(it) }
        }
        return if (changed.isEmpty()) this else copy(values = JsonObject(values + changed))
    }

    private fun applyAll(changes: List<RowChange>) {
        var pending = changes
        do {
            val left = pending.size
            pending = pending.filter { change ->
                val step = apply(change)
                step.applied?.let(applied::add)
                if (step.discarded) discarded++
                step.waiting
            }
        } while (pending.isNotEmpty() && pending.size < left)
        if (pending.isNotEmpty()) throw Incomplete(pending.size)
    }

    private fun apply(change: RowChange): Step {
        val table = tables.getValue(change.entity)
        require(change.values.keys == table.rules.columns.map { it.name }.toSet()) {
            "the row of ${change.entity} does not have the columns of this format"
        }
        val here = before[change.uid]?.takeIf { it.change.entity == change.entity } ?: table.find(change.uid)
        noteSplit(table.rules, change, here)
        return when {
            here == null -> written(table, change, null)

            here.change.values == change.values -> {
                if (table.rules.compare(change, here.change) > 0) note(change)
                Step()
            }

            // Two versions of the row that did not see each other: the one that loses is set aside here.
            table.rules.compare(change, here.change) <= 0 ->
                Step(discarded = unseen(here) && setAside(table.rules, change))

            else -> written(table, change, here)
        }
    }

    private fun noteSplit(rules: EntityRules, change: RowChange, here: StoredRow?) {
        val arriving = change.joinedInto() ?: return
        val held = here?.change?.joinedInto() ?: return
        if (arriving != held) {
            val (won, lost) = if (rules.compare(change, here.change) > 0) arriving to held else held to arriving
            split += Triple(rules.table, won, lost)
        }
    }

    private fun written(table: RowTable, change: RowChange, here: StoredRow?): Step {
        val joins = named.entries.firstOrNull { it.key.table == change.entity }?.value
        val fitted = joins?.fit(change) ?: change
        return if (!table.write(fitted, here)) {
            Step(waiting = true)
        } else {
            // A row joined on arrival is a change made here: the log already has it as one.
            if (fitted === change) note(change)
            val aside = here != null && unseen(here) && setAside(table.rules, here.change)
            Step(Applied(fitted, effectOf(fitted, here?.change)), discarded = aside)
        }
    }

    private fun unseen(here: StoredRow) = seen == 0L || here.seq > seen

    private fun effectOf(change: RowChange, before: RowChange?): Effect = when {
        change.values["deleted_at"]?.text() != null -> Effect.DELETED
        before == null || before.values["deleted_at"]?.text() != null -> Effect.CREATED
        else -> Effect.CHANGED
    }

    /**
     * Records the change that was applied under the time and writer it came with, at a new position of this log, so
     * that other peers receive it too.
     */
    private fun note(change: RowChange) {
        driver.run("UPDATE writer SET last_seq = last_seq + 1")
        driver.run("DELETE FROM change WHERE entity = ? AND uid = ?", listOf(change.entity, change.uid))
        driver.run(
            "INSERT INTO change (entity, uid, seq, stamp, device) SELECT ?, ?, last_seq, ?, ? FROM writer",
            listOf(change.entity, change.uid, change.stamp, change.device),
        )
    }

    /** Keeps a version that lost, when the table keeps them; answers whether it was kept. */
    private fun setAside(rules: EntityRules, lost: RowChange): Boolean {
        if (rules.keepsLosers) {
            driver.run(
                "INSERT INTO sync_discarded (entity, uid, values_json, stamp, device, replaced_at) " +
                    "VALUES (?, ?, ?, ?, ?, (SELECT now_ms FROM writer))",
                listOf(lost.entity, lost.uid, lost.values.toString(), lost.stamp, lost.device),
            )
            // What is kept is bounded per kind of row: the oldest go first.
            driver.run(
                "DELETE FROM sync_discarded WHERE entity = ? AND id NOT IN (SELECT id FROM sync_discarded " +
                    "WHERE entity = ? ORDER BY replaced_at DESC, id DESC LIMIT ?)",
                listOf(lost.entity, lost.entity, LOST_PER_KIND),
            )
        }
        return rules.keepsLosers
    }
}
