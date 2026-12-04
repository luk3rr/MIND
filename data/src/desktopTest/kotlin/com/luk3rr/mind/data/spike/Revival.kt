/*
 * Filename: Revival.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/** Removes a row that lost to a delete, keeping what this device had written and the other had not seen. */
private fun SQLiteConnection.remove(change: Change, uid: String, used: List<Dependent>, batch: Batch) {
    val table = tableNamed(change.table)
    wireRow(table, uid)?.let { keepIfLost(table.name, uid, it, change.base) }
    val owned = used.filter { it.owned }
    owned.forEach {
        val row = checkNotNull(wireRow(tableNamed(it.table), it.uid))
        keepIfLost(it.table, it.uid, row, batch.deletion(it.table, it.uid)?.base)
    }
    run("DELETE FROM ${table.name} WHERE uid = ?", uid)
    owned.forEach { accept(it.table, it.uid, change.version, deleted = true) }
}

/**
 * Sends a dependent of a revived row once more, so that it gets its links back over there. If the other device also
 * wrote it, and later, its content wins here first; only the links that the delete emptied come from this side.
 */
private fun SQLiteConnection.sendBack(dependent: Dependent, revived: Set<String>, batch: Batch) {
    val table = tableNamed(dependent.table)
    val theirs = batch.change(table.name, dependent.uid)
    val mine = versionOf(table.name, dependent.uid)
    val values = theirs?.values
    if (theirs != null && values != null && theirs.version > mine) {
        val current = checkNotNull(wireRow(table, dependent.uid))
        val links = table.refs.map { it.column }.filter { values[it] == null && current[it] in revived }
        val joined = values + links.associateWith { current[it] }
        if (joined != current) {
            keepIfLost(table.name, dependent.uid, current, theirs.base)
            write(table, dependent.uid, joined)
        }
        touch(table.name, dependent.uid, theirs.version)
    } else {
        val base = when {
            theirs == null -> baseOf(table.name, dependent.uid)
            values == null -> theirs.version
            else -> theirs.base
        }
        touch(table.name, dependent.uid, base)
    }
}

/**
 * The row stays although the other device deleted it: it goes back there, and so does everything that the delete
 * removed or unlinked over there.
 */
private fun SQLiteConnection.revive(change: Change, uid: String, used: List<Dependent>, batch: Batch) {
    touch(change.table, uid, change.version)
    val changed = used.filter { it.changed }
    val revived = changed.filter { it.owned }.map { it.uid }.toSet() + uid
    changed.forEach { sendBack(it, revived, batch) }
}

/**
 * The other device took a row written here over its own delete of it. It has the row again, but not what the delete
 * removed or unlinked there: the row is revived from here, once.
 */
internal fun SQLiteConnection.answerUndone(change: Change, uid: String, batch: Batch): Boolean {
    val table = tableNamed(change.table)
    val pending = baseOf(table.name, uid) < change.undone && wireRow(table, uid) != null
    if (pending) revive(change.copy(version = change.undone), uid, dependents(table.name, uid), batch)
    return pending
}

/**
 * Applies a delete. The latest action wins (FR-5): when the row, or something that uses it, was written after it was
 * deleted over there, the row stays here. A delete that was already answered this way is not answered again.
 */
internal fun SQLiteConnection.applyDelete(change: Change, uid: String, batch: Batch): Boolean {
    val table = tableNamed(change.table)
    val exists = wireRow(table, uid) != null
    val mine = versionOf(table.name, uid)
    val used = if (exists) dependents(table.name, uid) else emptyList()
    val newer = change.version > mine
    val usedLater = newer && used.any { versionOf(it.table, it.uid) > change.version }
    val rewritten = !newer && exists && baseOf(table.name, uid) < change.version
    return when {
        usedLater || rewritten -> {
            revive(change, uid, used, batch)
            true
        }

        newer -> {
            if (exists) remove(change, uid, used, batch)
            accept(table.name, uid, change.version, deleted = true)
            exists
        }

        else -> false
    }
}
