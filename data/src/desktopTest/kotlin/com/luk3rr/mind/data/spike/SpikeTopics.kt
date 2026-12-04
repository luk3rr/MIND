/*
 * Filename: SpikeTopics.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/**
 * Two topics created apart with the same name are one (ADR-6): the smaller `uid` stays, and the other becomes an
 * alias of it, so references that arrive with either one find the same row. Returns `null` when [change] has no twin
 * or brings nothing new, to be handled as any row, and otherwise whether something changed here. Renaming an existing
 * topic onto the name of another is left out of the prototype.
 */
internal fun SQLiteConnection.unifyTopic(change: Change): Boolean? {
    val name = change.values?.get("name") ?: return null
    val uid = resolve("topic", change.uid)
    val twin = value("SELECT uid FROM topic WHERE lower(name) = lower(?) AND uid != ?", name, uid) as String?
    if (twin == null || change.version <= versionOf("topic", uid)) return null
    if (value("SELECT 1 FROM topic WHERE uid = ?", uid) != null) return false
    val kept = minOf(twin, uid)
    val gone = maxOf(twin, uid)
    if (twin == gone) {
        run("UPDATE topic SET uid = ?, name = ? WHERE uid = ?", kept, name, gone)
        accept("topic", kept, change.version, deleted = false)
    }
    alias(gone, kept)
    return twin == gone
}

/**
 * A delete of one of two unified topics, made before the other appeared: the topic goes on under [uid]. The device
 * that deleted it emptied the links to it, so everything that uses the topic goes back there, once. Returns `null`
 * when [change] is not such a delete.
 */
internal fun SQLiteConnection.keepUnified(change: Change, uid: String, batch: Batch): Boolean? {
    val unified = change.table == "topic" && change.uid != uid && change.version <= versionOf("topic", uid)
    if (!unified || wireRow(tableNamed("topic"), uid) == null) return null
    val pending = value(
        "SELECT 1 FROM sync_alias WHERE tbl = 'topic' AND old = ? AND answered < ?",
        change.uid,
        change.version.stamp,
    ) != null
    if (pending) {
        run("UPDATE sync_alias SET answered = ? WHERE tbl = 'topic' AND old = ?", change.version.stamp, change.uid)
        revive(change, uid, dependents("topic", uid), batch)
    }
    return pending
}

/** From here on [gone] means [kept], also for what already meant [gone]. */
private fun SQLiteConnection.alias(gone: String, kept: String) {
    run("DELETE FROM sync_row WHERE tbl = 'topic' AND uid = ?", gone)
    run("DELETE FROM sync_alias WHERE tbl = 'topic' AND old = ?", kept)
    run("UPDATE sync_alias SET uid = ? WHERE tbl = 'topic' AND uid = ?", kept, gone)
    run("INSERT OR REPLACE INTO sync_alias (tbl, old, uid) VALUES ('topic', ?, ?)", gone, kept)
}
