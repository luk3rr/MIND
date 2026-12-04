/*
 * Filename: Version.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/** When and where a row was written. The greater one wins; the device only breaks ties (ADR-3). */
internal data class Version(val stamp: Long, val device: String) : Comparable<Version> {
    override fun compareTo(other: Version): Int = compareValuesBy(this, other, Version::stamp, Version::device)

    companion object {
        /** A row that already existed when the workspace was converted and was never written since. */
        val ORIGINAL = Version(0, "")
    }
}

internal fun SQLiteConnection.deviceName(): String = value("SELECT device FROM sync_state") as String

internal fun SQLiteConnection.versionOf(table: String, uid: String): Version =
    rows("SELECT stamp, device FROM sync_row WHERE tbl = ? AND uid = ?", table, uid).firstOrNull()
        ?.let { Version(it.getValue("stamp") as Long, it.getValue("device") as String) }
        ?: Version.ORIGINAL

/** The last version of the row that came from the other device, or that this one answered. */
internal fun SQLiteConnection.baseOf(table: String, uid: String): Version =
    rows("SELECT base_stamp, base_device FROM sync_row WHERE tbl = ? AND uid = ?", table, uid).firstOrNull()
        ?.let { Version(it.getValue("base_stamp") as Long, it.getValue("base_device") as String) }
        ?: Version.ORIGINAL

/** Keeps the clock ahead of what arrived, so whatever is written here next is newer than it. */
internal fun SQLiteConnection.observe(stamp: Long) = run("UPDATE sync_state SET clock = MAX(clock, ?)", stamp)

/** The delete that a write from the other device undid here, if any; the other device may not know about it. */
internal fun SQLiteConnection.undoneBy(table: String, uid: String): Version = rows(
    "SELECT CASE WHEN deleted = 1 THEN stamp ELSE undone_stamp END AS s, " +
        "CASE WHEN deleted = 1 THEN device ELSE undone_device END AS d FROM sync_row WHERE tbl = ? AND uid = ?",
    table,
    uid,
).firstOrNull()?.let { Version(it.getValue("s") as Long, it.getValue("d") as String) } ?: Version.ORIGINAL

/** Records a version that arrived: it is also the base of the next change made here. */
internal fun SQLiteConnection.accept(table: String, uid: String, version: Version, deleted: Boolean) {
    val undone = if (deleted) Version.ORIGINAL else undoneBy(table, uid)
    run("UPDATE sync_state SET seq = seq + 1")
    run(
        "INSERT OR REPLACE INTO sync_row SELECT ?, ?, seq, ?, ?, ?, ?, ?, ?, ? FROM sync_state",
        table,
        uid,
        version.stamp,
        version.device,
        version.stamp,
        version.device,
        if (deleted) 1 else 0,
        undone.stamp,
        undone.device,
    )
}

/** Writes a row again as a change of this device built on [base], so that it travels once more. */
internal fun SQLiteConnection.touch(table: String, uid: String, base: Version) {
    run(TICK)
    run(
        "INSERT OR REPLACE INTO sync_row SELECT ?, ?, seq, clock, device, ?, ?, 0, 0, '' FROM sync_state",
        table,
        uid,
        base.stamp,
        base.device,
    )
}
