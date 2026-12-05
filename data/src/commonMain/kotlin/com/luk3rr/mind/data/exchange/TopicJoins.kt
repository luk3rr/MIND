/*
 * Filename: TopicJoins.kt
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

/** The tables whose rows point at a topic. */
private val POINTING = listOf("item", "generation_run", "study_session")

/** Marks the identifier of a topic made to replace topics that were joined into each other. */
private const val CROSSED = "!"

private class Topic(val id: Long, val uid: String, val name: String, val live: Boolean, val into: String?)

/**
 * Keeps one topic per name, and sends what points at a joined topic to the one that stayed. A join made here because
 * two names met is a change of this device and travels; pointing a row at the topic that stayed is not, since every
 * device does the same when it learns of the join.
 */
internal class TopicJoins(private val driver: SqlDriver) {
    private fun topics(): List<Topic> =
        driver.rows("SELECT id, uid, name, deleted_at IS NULL, merged_into FROM topic") {
            with(Columns(it)) {
                Topic(checkNotNull(long()), checkNotNull(text()), checkNotNull(text()), long() == 1L, text())
            }
        }

    private fun join(uid: String, into: String) {
        driver.markDeleted("topic", "uid = ?", listOf(uid))
        driver.run("UPDATE topic SET merged_into = ? WHERE uid = ?", listOf(into, uid))
    }

    /**
     * Frees the names of the local topics that [arriving] rows are about to rename, so that names exchanged between
     * topics do not look like two topics with one name while only part of them is written.
     */
    fun release(arriving: List<String>) = arriving.forEach {
        driver.run("UPDATE topic SET name = char(1) || uid WHERE uid = ?", listOf(it))
    }

    /**
     * [change] as it can be written here. A live topic whose name another one has is one topic with it: the one with
     * the smaller identifier stays. Answers the row of [change] already joined when it is the one that goes.
     */
    fun fit(change: RowChange): RowChange {
        if (change.values["deleted_at"]?.text() != null) return change
        val name = checkNotNull(change.values["name"]?.text())
        val twins = topics().filter { it.live && it.uid != change.uid && it.name.lowercase() == name.lowercase() }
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
        val byUid = topics().associateBy { it.uid }
        val from = last(byUid, lost) ?: return
        val to = last(byUid, won) ?: return
        if (from.uid != to.uid) join(from.uid, to.uid)
    }

    /** Where the chain of joins from [uid] ends; for a ring, its member with the smallest identifier. */
    private fun last(byUid: Map<String, Topic>, uid: String): Topic? {
        val path = mutableListOf<Topic>()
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
            if (topics().none { it.uid == replacement }) {
                val twins = topics().filter { it.live && it.name.lowercase() == first.name.lowercase() }
                twins.forEach { join(it.uid, replacement) }
                driver.run("INSERT INTO topic (uid, name) VALUES (?, ?)", listOf(replacement, first.name))
            }
            ring.forEach { join(it.uid, replacement) }
            ring = ring()
        }
    }

    private fun ring(): List<Topic>? {
        val byUid = topics().associateBy { it.uid }
        return byUid.values.firstNotNullOfOrNull { start ->
            val path = mutableListOf<Topic>()
            var next: Topic? = start
            while (next != null && next !in path) {
                path += next
                next = next.into?.let(byUid::get)
            }
            next?.let { path.subList(path.indexOf(it), path.size) }
        }
    }

    /** The identifier of each joined topic and of the one that stayed in its place. */
    fun stayed(): Map<String, String> {
        val byUid = topics().associateBy { it.uid }
        return byUid.values.filter { it.into != null }
            .associate { it.uid to checkNotNull(last(byUid, it.uid)).uid }
    }

    /** Points what points at a joined topic to the one that stayed, leaving the log as it was. */
    fun repoint() {
        val ids = topics().associate { it.uid to it.id }
        stayed().forEach { (joined, kept) ->
            POINTING.forEach { table -> repoint(table, ids.getValue(joined), ids.getValue(kept)) }
        }
    }

    private fun repoint(table: String, from: Long, to: Long) {
        val rows = driver.rows("SELECT id, uid FROM $table WHERE topic_id = ?", listOf(from)) {
            with(Columns(it)) { checkNotNull(long()) to checkNotNull(text()) }
        }
        rows.forEach { (id, uid) ->
            val noted = driver.rows(
                "SELECT seq, stamp, device FROM change WHERE entity = ? AND uid = ?",
                listOf(table, uid),
            ) { with(Columns(it)) { listOf(long(), long(), text()) } }.firstOrNull()
            driver.run("UPDATE $table SET topic_id = ? WHERE id = ?", listOf(to, id))
            driver.run("DELETE FROM change WHERE entity = ? AND uid = ?", listOf(table, uid))
            if (noted != null) {
                driver.run(
                    "INSERT INTO change (entity, uid, seq, stamp, device) VALUES (?, ?, ?, ?, ?)",
                    listOf(table, uid) + noted,
                )
            }
        }
    }
}
