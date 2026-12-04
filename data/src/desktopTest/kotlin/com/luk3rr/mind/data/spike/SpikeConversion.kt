/*
 * Filename: SpikeConversion.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

private val BOOKKEEPING = listOf(
    "CREATE TABLE sync_state (device TEXT NOT NULL, seq INTEGER NOT NULL, clock INTEGER NOT NULL, " +
        "skew INTEGER NOT NULL, applying INTEGER NOT NULL)",
    "CREATE TABLE sync_row (tbl TEXT NOT NULL, uid TEXT NOT NULL, seq INTEGER NOT NULL, stamp INTEGER NOT NULL, " +
        "device TEXT NOT NULL, base_stamp INTEGER NOT NULL, base_device TEXT NOT NULL, deleted INTEGER NOT NULL, " +
        "undone_stamp INTEGER NOT NULL DEFAULT 0, undone_device TEXT NOT NULL DEFAULT '', PRIMARY KEY (tbl, uid))",
    "CREATE TABLE sync_loser (id INTEGER PRIMARY KEY AUTOINCREMENT, tbl TEXT NOT NULL, uid TEXT NOT NULL, " +
        "row_json TEXT NOT NULL, stamp INTEGER NOT NULL, device TEXT NOT NULL)",
    "CREATE TABLE sync_gone (tbl TEXT NOT NULL, uid TEXT NOT NULL, id INTEGER NOT NULL, PRIMARY KEY (tbl, uid))",
    "CREATE TABLE sync_alias (tbl TEXT NOT NULL, old TEXT NOT NULL, uid TEXT NOT NULL, PRIMARY KEY (tbl, old))",
    "INSERT INTO sync_state VALUES ('unset', 0, 0, 0, 0)",
)

private const val RECORDING = "(SELECT applying FROM sync_state) = 0"

/** The wall clock of the device in milliseconds; `skew` lets a test set it wrong. */
private const val NOW = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER) + skew"

/** Moves the hybrid clock forward: the wall clock, but never behind anything this replica has seen. */
internal const val TICK = "UPDATE sync_state SET seq = seq + 1, clock = MAX(clock + 1, $NOW)"

/** Notes a change made here, keeping the base of the row: the last version of it that came from elsewhere. */
private fun record(table: String, uid: String, deleted: Int, from: String = "", filter: String = "true") =
    "$TICK; INSERT INTO sync_row (tbl, uid, seq, stamp, device, base_stamp, base_device, deleted) " +
        "SELECT '$table', $uid, seq, clock, device, 0, '', $deleted " +
        "FROM sync_state$from WHERE $filter ON CONFLICT (tbl, uid) DO UPDATE SET " +
        "seq = excluded.seq, stamp = excluded.stamp, device = excluded.device, deleted = excluded.deleted;"

/** Keeps the local number of a deleted row, also when the delete came from elsewhere. */
private fun remember(table: String) = "CREATE TRIGGER sync_${table}_gone AFTER DELETE ON $table " +
    "BEGIN INSERT OR REPLACE INTO sync_gone VALUES ('$table', OLD.uid, OLD.id); END"

/**
 * An update that only writes columns of this device, or empties links whose target was just deleted, changes nothing
 * that travels: the delete travels by itself. Recording it would make the row look edited, and newer than edits made
 * elsewhere.
 */
private fun SQLiteConnection.cleanUp(table: SyncedTable): String? {
    val emptied = table.refs.filter { onDelete(table, it) == "SET NULL" }.associateBy { it.column }
    if (emptied.isEmpty() && table.local.isEmpty()) return null
    val travelling =
        rows("PRAGMA table_info(${table.name})").map { it.getValue("name") as String } - table.local.toSet()
    return travelling.joinToString(" AND ") { column ->
        val same = "NEW.$column IS OLD.$column"
        emptied[column]?.let { ref ->
            "($same OR (NEW.$column IS NULL AND NOT EXISTS (SELECT 1 FROM ${ref.table} WHERE id = OLD.$column)))"
        } ?: same
    }
}

private fun SQLiteConnection.triggers(table: SyncedTable): List<String> {
    val name = table.name
    val fill = "UPDATE $name SET uid = COALESCE(uid, ${table.newUid}) WHERE rowid = NEW.rowid;"
    val ofNewRow = record(name, "t.uid", 0, ", $name t", "t.rowid = NEW.rowid")
    val edited = cleanUp(table)?.let { " AND NOT ($it)" }.orEmpty()
    return listOfNotNull(
        table.localId?.let { remember(name) },
        "CREATE TRIGGER sync_${name}_ai AFTER INSERT ON $name WHEN $RECORDING BEGIN $fill $ofNewRow END",
        "CREATE TRIGGER sync_${name}_au AFTER UPDATE ON $name WHEN $RECORDING AND NEW.uid IS NOT NULL$edited " +
            "BEGIN ${record(name, "NEW.uid", 0)} END",
        "CREATE TRIGGER sync_${name}_ad AFTER DELETE ON $name WHEN $RECORDING " +
            "BEGIN ${record(name, "OLD.uid", 1)} END",
    )
}

/**
 * Turns a workspace database of the current format into one that can be synchronized row by row. The rows that
 * already exist get a `uid` derived from the workspace, the table and the local id (ADR-10), so two copies of the
 * same workspace converted apart still agree.
 */
internal fun SQLiteConnection.convertForSync(workspaceKey: String) = transaction {
    BOOKKEEPING.forEach { run(it) }
    keepApprovalFacts(RECORDING)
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
