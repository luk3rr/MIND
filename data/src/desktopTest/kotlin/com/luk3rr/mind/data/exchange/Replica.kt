/*
 * Filename: Replica.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.data.ChangeWriter
import com.luk3rr.mind.data.migrateFile
import com.luk3rr.mind.data.open
import com.luk3rr.mind.data.sqlTexts
import com.luk3rr.mind.data.writableDriver
import java.io.File

internal const val START = 1_773_154_800_000L

/** A fictitious copy of a workspace held by the writer [device], with its own clock. */
internal class Replica(root: File, val device: String, source: File? = null) {
    val database = File(root, "$device/workspace.db")
    var now = START

    init {
        database.parentFile.mkdirs()
        if (source == null) migrateFile(database) else source.copyTo(database)
    }

    fun <T> exchange(block: (RowExchange) -> T): T = writableDriver(database.path).use { driver ->
        block(RowExchange(driver, WORKSPACE_RULES, ChangeWriter(device) { now }))
    }

    /** Writes as the app does: the statements are changes of this device, at its time. */
    fun sql(vararg statements: String) {
        now += 1_000
        writableDriver(database.path).use { driver ->
            driver.execute(null, "UPDATE writer SET device = '$device', now_ms = $now", 0)
            statements.forEach { driver.execute(null, it, 0) }
        }
    }

    fun texts(query: String): List<String> = database.sqlTexts(query)

    fun text(query: String): String = texts(query).single()

    /** Takes what [other] has to say since the last exchange, as the engine does. */
    fun pull(other: Replica): Merged {
        val mine = exchange { it.head() }
        val theirs = other.exchange { it.head() }
        val since = exchange { it.resume(theirs) }
        val batch = other.exchange { it.export(since, mine.writer) }
        val merged = exchange { it.merge(batch) }
        if (merged is Merged.Whole) other.exchange { it.noteSeen(mine.logId, batch.upTo) }
        return merged
    }

    fun everything(): ChangeBatch = exchange { it.export(null, "") }

    /** Every synced row as it travels, with the version it has, in an order that does not depend on the device. */
    fun content(): List<String> = everything().changes
        .map { "${it.entity} ${it.uid} ${it.stamp} ${it.device} ${it.values.toSortedMap()}" }
        .sorted()

    fun cited(): List<String> = open(database) { connection ->
        connection.sqlTexts("SELECT citations_json FROM chat_message ORDER BY uid")
    }
}

/** Exchanges every pair until nothing changes anywhere. */
internal fun settle(vararg replicas: Replica) {
    repeat(MAX_ROUNDS) {
        var changed = false
        for (one in replicas) {
            for (other in replicas) {
                if (one === other) continue
                val merged = one.pull(other)
                check(merged is Merged.Whole) { "left waiting: $merged" }
                changed = changed || merged.applied.isNotEmpty()
            }
        }
        if (!changed) return
    }
    error("the replicas never stopped changing")
}

private const val MAX_ROUNDS = 20

/** What a person does on one device: a material, a topic, a card studied and a chat answer about it. */
internal fun Replica.study(name: String) = sql(
    "INSERT INTO material (title, kind, filename, stored_path, status, job_id, created_at) VALUES " +
        "('$name', 'text', 'a.txt', 'files/$name/a.txt', 'ready', 7, '2026-03-01T10:00:00.000Z')",
    "INSERT INTO chunk (material_id, ordinal, text) VALUES (${idOf("material", "title", name)}, 0, 'About $name.')",
    "INSERT INTO topic (name) VALUES ('Topic $name')",
    "INSERT INTO generation_run (kind, subtype, material_id, topic_id, model, requested, created_at) VALUES " +
        "('card', 'basic', ${idOf("material", "title", name)}, ${idOf("topic", "name", "Topic $name")}, 'fake', 1, " +
        "'2026-03-01T11:00:00.000Z')",
    "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, created_at) VALUES " +
        "((SELECT max(id) FROM generation_run), 'card', 'basic', '{\"front\":\"$name\"}', 'approved', " +
        "${idOf("topic", "name", "Topic $name")}, (SELECT max(id) FROM chunk), '2026-03-01T12:00:00.000Z')",
    "INSERT INTO item (run_id, kind, subtype, payload_json, status, origin, origin_item_id, created_at) VALUES " +
        "((SELECT max(id) FROM generation_run), 'card', 'basic', '{\"front\":\"again $name\"}', 'approved', " +
        "'notebook', (SELECT max(id) FROM item), '2026-03-01T13:00:00.000Z')",
    "INSERT INTO card_state (item_id, fsrs_json, due, updated_at) VALUES (${itemOf(name)}, '{}', " +
        "'2026-03-05', '2026-03-01T12:00:00.000Z')",
    "INSERT INTO review_log (item_id, rating, reviewed_at, day) VALUES (${itemOf(name)}, 3, " +
        "'2026-03-02T09:00:00.000Z', '2026-03-02')",
    "INSERT INTO attempt (item_id, answer, correct, seconds, answered_at, day) VALUES (${itemOf(name)}, 'A', 1, " +
        "2.5, '2026-03-02T10:00:00.000Z', '2026-03-02')",
    "INSERT INTO pretest_attempt (item_id, round_id, answer, correct, answered_at, day) VALUES (${itemOf(name)}, " +
        "'r', 'B', 0, '2026-03-02T11:00:00.000Z', '2026-03-02')",
    "INSERT INTO study_session (started_at, ended_at, seconds, source, day, material_id) VALUES " +
        "('2026-03-02T09:00:00.000Z', '2026-03-02T09:10:00.000Z', 600, 'review', '2026-03-02', " +
        "${idOf("material", "title", name)})",
    "INSERT INTO chat_message (question, answer, supported, citations_json, cost_usd, created_at) VALUES " +
        "('Why $name?', 'Because.', 1, '[{\"chunkId\":' || (SELECT max(id) FROM chunk) || ',\"materialId\":' || " +
        "${idOf("material", "title", name)} || ',\"quote\":\"About\"}]', 0.001, '2026-03-02T12:00:00.000Z')",
    "INSERT INTO image (hash, ext, mime, bytes, width, height, created_at) VALUES ('hash$name', 'png', " +
        "'image/png', 10, 1, 1, '2026-03-02T13:00:00.000Z')",
    "INSERT INTO meta (key, value) VALUES ('reader.lastPage.' || (SELECT uid FROM material WHERE title = " +
        "'$name'), '3')",
)

internal fun idOf(table: String, column: String, value: String) = "(SELECT id FROM $table WHERE $column = '$value')"

/** The card `study(name)` made. */
internal fun itemOf(name: String) = "(SELECT id FROM item WHERE payload_json = '{\"front\":\"$name\"}')"
