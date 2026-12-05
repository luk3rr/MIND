/*
 * Filename: BatchMerge.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.RowChange
import com.luk3rr.mind.data.run

/** What happened to one row when a batch was applied. */
internal enum class Effect { CREATED, CHANGED, DELETED }

internal data class Applied(val change: RowChange, val effect: Effect)

/** The result of applying a batch. */
internal sealed interface Merged {
    /** Everything was applied: the rows that changed here and how many versions that lost were set aside. */
    data class Whole(val applied: List<Applied>, val discarded: Int) : Merged

    /** Something pointed at rows that are not here, so nothing was applied. */
    data class Waiting(val rows: Int) : Merged
}

/** Thrown to undo the transaction of a batch that cannot be applied whole. */
internal class Incomplete(val rows: Int) : RuntimeException()

private class Step(val applied: Applied? = null, val discarded: Boolean = false, val waiting: Boolean = false)

/**
 * Applies one batch inside the transaction already open. [seen] is the position of this log the peer is known to
 * have: what was changed here after it did not see what arrives.
 */
internal class BatchMerge(
    private val driver: SqlDriver,
    /** The tables of the exchange, each after the ones its rows point to. */
    private val tables: Map<String, RowTable>,
    private val seen: Long,
    private val nowMs: Long,
) {
    private val applied = mutableListOf<Applied>()
    private var discarded = 0

    fun apply(batch: ChangeBatch): Merged.Whole {
        val byEntity = batch.changes.groupBy { it.entity }
        require(byEntity.keys.all { it in tables }) { "unknown entity in the exchange: ${byEntity.keys}" }
        var pending = tables.keys.flatMap { byEntity[it].orEmpty() }
        do {
            val before = pending.size
            pending = pending.filter { change ->
                val step = apply(change)
                step.applied?.let(applied::add)
                if (step.discarded) discarded++
                step.waiting
            }
        } while (pending.isNotEmpty() && pending.size < before)
        if (pending.isNotEmpty()) throw Incomplete(pending.size)
        batch.changes.maxOfOrNull { it.stamp }?.let {
            driver.run("UPDATE writer SET last_stamp = max(last_stamp, ?)", listOf(it))
        }
        return Merged.Whole(applied, discarded)
    }

    private fun apply(change: RowChange): Step {
        val table = tables.getValue(change.entity)
        require(change.values.keys == table.rules.columns.map { it.name }.toSet()) {
            "the row of ${change.entity} does not have the columns of this format"
        }
        val here = table.find(change.uid)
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

    private fun written(table: RowTable, change: RowChange, here: StoredRow?): Step = if (!table.write(change, here)) {
        Step(waiting = true)
    } else {
        note(change)
        val aside = here != null && unseen(here) && setAside(table.rules, here.change)
        Step(Applied(change, effectOf(change, here?.change)), discarded = aside)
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
                    "VALUES (?, ?, ?, ?, ?, ?)",
                listOf(lost.entity, lost.uid, lost.values.toString(), lost.stamp, lost.device, nowMs),
            )
        }
        return rules.keepsLosers
    }
}
