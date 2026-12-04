/*
 * Filename: SpikeCounters.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/** The counters of a generation that follow from its items. Each device computes its own; they do not travel. */
internal val COUNTERS = listOf("approved", "approved_unedited", "discarded_review")

/** Runs that hold items written or imported by the person: the app never counts reviews on them. */
private const val REVIEWABLE = "kind NOT IN ('notebook', 'manual', 'reader', 'import')"

private const val OF_RUN = "(SELECT COUNT(*) FROM item i WHERE i.run_id = generation_run.id AND "

private const val RECOUNT = "UPDATE generation_run SET " +
    "approved = $OF_RUN i.approved_at IS NOT NULL), " +
    "approved_unedited = $OF_RUN i.approved_at IS NOT NULL AND i.approved_as_is), " +
    "discarded_review = $OF_RUN i.status = 'discarded' AND i.approved_at IS NULL) " +
    "WHERE $REVIEWABLE"

/** Sets the counters of every reviewed run from its items, as the sum of what the app counts one by one. */
internal fun SQLiteConnection.recount() = run(RECOUNT)

/**
 * "Approved without editing" is a fact about the moment of approval, and the current format does not keep it per item:
 * an item edited after being approved looks like one edited before. The converted format keeps it on the item. For
 * the items that already exist, the ones never edited count, plus as many edited ones as the run's counter asks for.
 */
internal fun SQLiteConnection.keepApprovalFacts(recording: String) {
    run("ALTER TABLE item ADD COLUMN approved_as_is INTEGER NOT NULL DEFAULT 0")
    // Counting by run reads the items of each run: without this index every merge scans all items once per run.
    run("CREATE INDEX ix_sync_item_run ON item (run_id, status, approved_at, approved_as_is)")
    run("UPDATE item SET approved_as_is = 1 WHERE approved_at IS NOT NULL AND NOT edited")
    run(
        "UPDATE item SET approved_as_is = 1 WHERE id IN (SELECT id FROM (SELECT i.id, " +
            "ROW_NUMBER() OVER (PARTITION BY i.run_id ORDER BY i.id) AS place, r.approved_unedited - " +
            "(SELECT COUNT(*) FROM item u WHERE u.run_id = r.id AND u.approved_as_is) AS missing " +
            "FROM item i JOIN generation_run r ON r.id = i.run_id " +
            "WHERE i.approved_at IS NOT NULL AND i.edited) WHERE place <= missing)",
    )
    run(
        "CREATE TRIGGER sync_item_approval AFTER UPDATE OF approved_at ON item WHEN $recording " +
            "AND OLD.approved_at IS NULL AND NEW.approved_at IS NOT NULL " +
            "BEGIN UPDATE item SET approved_as_is = NOT NEW.edited WHERE id = NEW.id; END",
    )
}

/** The counters of each run, by `uid`. */
internal fun SQLiteConnection.counters(): Map<Any?, List<Any?>> =
    rows("SELECT uid, ${COUNTERS.joinToString()} FROM generation_run")
        .associate { row -> row["uid"] to COUNTERS.map { row[it] } }
