/*
 * Filename: SpikeTopics.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/**
 * Two topics created apart with the same name are one (ADR-6): the smaller `uid` stays, and the other becomes an
 * alias of it, so references that arrive with either one find the same row. Returns whether [change] is done with.
 * Renaming an existing topic onto the name of another is left out of the prototype.
 */
internal fun SQLiteConnection.unifyTopic(change: Change): Boolean {
    val name = change.values?.get("name") ?: return false
    val twin = value("SELECT uid FROM topic WHERE lower(name) = lower(?) AND uid != ?", name, change.uid) as String?
        ?: return false
    if (value("SELECT 1 FROM topic WHERE uid = ?", change.uid) != null) return true
    val kept = minOf(twin, change.uid)
    val gone = maxOf(twin, change.uid)
    if (twin == gone) {
        run("UPDATE topic SET uid = ?, name = ? WHERE uid = ?", kept, name, gone)
        accept("topic", kept, change.version, deleted = false)
    }
    run("DELETE FROM sync_row WHERE tbl = 'topic' AND uid = ?", gone)
    run("INSERT OR REPLACE INTO sync_alias VALUES ('topic', ?, ?)", gone, kept)
    return true
}
