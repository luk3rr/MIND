/*
 * Filename: NameJoins.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.RowChange
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.markDeleted
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run
import com.luk3rr.mind.data.writeTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A synced table whose rows are told apart by a name that only one live row has (compared without case): the topics,
 * the folders of the materials and the collections. [pointing] are the tables whose rows hold the local number of one
 * of its rows in [column].
 */
internal data class NamedTable(
    val table: String,
    val column: String,
    val pointing: List<String>,
    /** The table also notes when a row was made, which a row made here to replace others has to say. */
    val stamped: Boolean = false,
)

/** The tables of names, each before the ones that point at it. */
internal val NAMED_TABLES = listOf(
    NamedTable("topic", "topic_id", listOf("item", "generation_run", "study_session")),
    NamedTable("material_folder", "folder_id", listOf("material")),
    // The links of a collection hold its global identifier and are read through `merged_into`, so nothing is repointed.
    NamedTable("collection", "", emptyList(), stamped = true),
)

/** Marks the identifier of a row made to replace rows that were joined into each other. */
private const val CROSSED = "!"

private class Named(val id: Long, val uid: String, val name: String, val live: Boolean, val into: String?)

/**
 * Keeps one row of [named] per name, and sends what points at a joined row to the one that stayed. A join made here
 * because two names met is a change of this device and travels; pointing a row at the one that stayed is not, since
 * every device does the same when it learns of the join.
 */
internal class NameJoins(private val driver: SqlDriver, private val named: NamedTable) {
    private val table = named.table

    private fun rowsOf(): List<Named> =
        driver.rows("SELECT rowid, uid, name, deleted_at IS NULL, merged_into FROM $table") {
            with(Columns(it)) {
                Named(checkNotNull(long()), checkNotNull(text()), checkNotNull(text()), long() == 1L, text())
            }
        }

    private fun join(uid: String, into: String) {
        driver.markDeleted(table, "uid = ?", listOf(uid))
        driver.run("UPDATE $table SET merged_into = ? WHERE uid = ?", listOf(into, uid))
    }

    /**
     * Frees the names of the local topics that [arriving] rows are about to rename, so that names exchanged between
     * topics do not look like two topics with one name while only part of them is written.
     */
    fun release(arriving: List<String>) = arriving.forEach {
        driver.run("UPDATE $table SET name = char(1) || uid WHERE uid = ?", listOf(it))
    }

    /**
     * [change] as it can be written here. A live topic whose name another one has is one topic with it: the one with
     * the smaller identifier stays. Answers the row of [change] already joined when it is the one that goes.
     */
    fun fit(change: RowChange): RowChange {
        if (change.values["deleted_at"]?.text() != null) return change
        val name = checkNotNull(change.values["name"]?.text())
        val twins = rowsOf().filter { it.live && it.uid != change.uid && it.name.lowercase() == name.lowercase() }
        val kept = (twins.map { it.uid } + change.uid).min()
        twins.filter { it.uid != kept }.forEach { join(it.uid, kept) }
        return if (kept == change.uid) {
            change
        } else {
            val joined = mapOf("deleted_at" to JsonPrimitive(driver.writeTime()), "merged_into" to JsonPrimitive(kept))
            change.copy(values = JsonObject(change.values + joined))
        }
    }

    /**
     * A topic joined into two others on two devices makes the three one: what already followed the join that [lost]
     * follows on to where the topic went.
     */
    fun unite(lost: String, won: String) {
        val byUid = rowsOf().associateBy { it.uid }
        val from = last(byUid, lost) ?: return
        val to = last(byUid, won) ?: return
        if (from.uid != to.uid) join(from.uid, to.uid)
    }

    /** Where the chain of joins from [uid] ends; for a ring, its member with the smallest identifier. */
    private fun last(byUid: Map<String, Named>, uid: String): Named? {
        val path = mutableListOf<Named>()
        var next = byUid[uid]
        while (next != null && next !in path) {
            path += next
            next = next.into?.let(byUid::get)
        }
        return next?.let { path.subList(path.indexOf(it), path.size).minBy { member -> member.uid } }
            ?: path.lastOrNull()
    }

    /**
     * Two devices may each join one of two topics into the other. Such a ring is replaced by one topic, with an
     * identifier every device derives the same way.
     */
    fun openRings() {
        var ring = ring()
        while (ring != null) {
            val first = ring.minBy { it.uid }
            val replacement = CROSSED + first.uid
            if (rowsOf().none { it.uid == replacement }) {
                val twins = rowsOf().filter { it.live && it.name.lowercase() == first.name.lowercase() }
                twins.forEach { join(it.uid, replacement) }
                if (named.stamped) {
                    driver.run(
                        "INSERT INTO $table (uid, name, created_at) VALUES (?, ?, ?)",
                        listOf(replacement, first.name, driver.writeTime()),
                    )
                } else {
                    driver.run("INSERT INTO $table (uid, name) VALUES (?, ?)", listOf(replacement, first.name))
                }
            }
            ring.forEach { join(it.uid, replacement) }
            ring = ring()
        }
    }

    private fun ring(): List<Named>? {
        val byUid = rowsOf().associateBy { it.uid }
        return byUid.values.firstNotNullOfOrNull { start ->
            val path = mutableListOf<Named>()
            var next: Named? = start
            while (next != null && next !in path) {
                path += next
                next = next.into?.let(byUid::get)
            }
            next?.let { path.subList(path.indexOf(it), path.size) }
        }
    }

    /** The identifier of each joined topic and of the one that stayed in its place. */
    fun stayed(): Map<String, String> {
        val byUid = rowsOf().associateBy { it.uid }
        return byUid.values.filter { it.into != null }
            .associate { it.uid to checkNotNull(last(byUid, it.uid)).uid }
    }

    /** Points what points at a joined topic to the one that stayed, leaving the log as it was. */
    fun repoint() {
        val ids = rowsOf().associate { it.uid to it.id }
        stayed().forEach { (joined, kept) ->
            named.pointing.forEach { from -> repoint(from, ids.getValue(joined), ids.getValue(kept)) }
        }
    }

    private fun repoint(pointing: String, from: Long, to: Long) {
        val rows = driver.rows("SELECT id, uid FROM $pointing WHERE ${named.column} = ?", listOf(from)) {
            with(Columns(it)) { checkNotNull(long()) to checkNotNull(text()) }
        }
        rows.forEach { (id, uid) ->
            driver.unrecorded(pointing, uid) {
                run("UPDATE $pointing SET ${named.column} = ? WHERE id = ?", listOf(to, id))
            }
        }
    }
}
