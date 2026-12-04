/*
 * Filename: SpikeConversion.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

private val BOOKKEEPING = listOf(
    "CREATE TABLE sync_state (device TEXT NOT NULL, seq INTEGER NOT NULL, applying INTEGER NOT NULL)",
    "CREATE TABLE sync_row (tbl TEXT NOT NULL, uid TEXT NOT NULL, seq INTEGER NOT NULL, device TEXT NOT NULL, " +
        "deleted INTEGER NOT NULL, PRIMARY KEY (tbl, uid))",
    "CREATE TABLE sync_alias (tbl TEXT NOT NULL, old TEXT NOT NULL, uid TEXT NOT NULL, PRIMARY KEY (tbl, old))",
    "INSERT INTO sync_state VALUES ('unset', 0, 0)",
)

private const val RECORDING = "(SELECT applying FROM sync_state) = 0"

private fun record(table: String, uid: String, from: String, deleted: Int) = "UPDATE sync_state SET seq = seq + 1; " +
    "INSERT OR REPLACE INTO sync_row SELECT '$table', $uid, seq, device, $deleted FROM sync_state$from;"

private fun triggers(table: SyncedTable): List<String> {
    val name = table.name
    val fill = "UPDATE $name SET uid = COALESCE(uid, ${table.newUid}) WHERE rowid = NEW.rowid;"
    val ofNewRow = record(name, "t.uid", ", $name t WHERE t.rowid = NEW.rowid", 0)
    return listOf(
        "CREATE TRIGGER sync_${name}_ai AFTER INSERT ON $name WHEN $RECORDING BEGIN $fill $ofNewRow END",
        "CREATE TRIGGER sync_${name}_au AFTER UPDATE ON $name WHEN $RECORDING AND NEW.uid IS NOT NULL " +
            "BEGIN ${record(name, "NEW.uid", "", 0)} END",
        "CREATE TRIGGER sync_${name}_ad AFTER DELETE ON $name WHEN $RECORDING " +
            "BEGIN ${record(name, "OLD.uid", "", 1)} END",
    )
}

/**
 * Turns a workspace database of the current format into one that can be synchronized row by row. The rows that
 * already exist get a `uid` derived from the workspace, the table and the local id (ADR-10), so two copies of the
 * same workspace converted apart still agree.
 */
internal fun SQLiteConnection.convertForSync(workspaceKey: String) = transaction {
    BOOKKEEPING.forEach { run(it) }
    for (table in SYNCED) {
        run("ALTER TABLE ${table.name} ADD COLUMN uid TEXT")
        val existing = when {
            table.localId != null -> "'$workspaceKey:${table.name}:' || ${table.localId}"
            else -> table.newUid
        }
        run("UPDATE ${table.name} SET uid = $existing")
        run("CREATE UNIQUE INDEX ux_${table.name}_uid ON ${table.name} (uid)")
        triggers(table).forEach { run(it) }
    }
}
