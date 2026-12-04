/*
 * Filename: SpikeDevices.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.luk3rr.mind.data.BundledSqlDriver
import com.luk3rr.mind.data.GeneratedMigrations
import com.luk3rr.mind.data.MigrationRunner
import java.io.File
import java.nio.file.Files

private const val WHEN = "2026-12-01T10:00:00.000Z"

/** Every database of a run lives under one folder, removed when the tests end. */
private val TEMPORARY = Files.createTempDirectory("mind-spike").also { root ->
    Runtime.getRuntime().addShutdownHook(Thread { root.toFile().deleteRecursively() })
}

internal fun openDatabase(file: File): SQLiteConnection =
    BundledSQLiteDriver().open(file.absolutePath).also { it.run("PRAGMA foreign_keys = ON") }

/** A fictitious workspace in the current format, made with the real migrations, with a row in every synced table. */
internal fun currentWorkspace(): File {
    val folder = Files.createTempDirectory(TEMPORARY, "workspace").toFile()
    val file = File(folder, "workspace.db")
    openDatabase(file).use { db ->
        MigrationRunner(BundledSqlDriver(db)) { WHEN }.apply(GeneratedMigrations.workspace)
        db.study("Célula", "Biologia")
        db.run(
            "INSERT INTO image (hash, ext, mime, bytes, width, height, created_at) VALUES ('aa', 'png', " +
                "'image/png', 1, 1, 1, ?)",
            WHEN,
        )
    }
    return file
}

/** What a person does on one device: a material, a topic, a run, a card studied and a chat answer about it. */
internal fun SQLiteConnection.study(title: String, topic: String) {
    run(
        "INSERT INTO material (title, kind, filename, stored_path, created_at) VALUES (?, 'txt', 'a.txt', 'a', ?)",
        title,
        WHEN,
    )
    val material = lastId()
    run("INSERT INTO chunk (material_id, ordinal, text) VALUES (?, 0, ?)", material, "Texto sobre $title")
    val chunk = lastId()
    if (value("SELECT id FROM topic WHERE lower(name) = lower(?)", topic) == null) {
        run("INSERT INTO topic (name) VALUES (?)", topic)
    }
    val topicId = value("SELECT id FROM topic WHERE lower(name) = lower(?)", topic)
    run(
        "INSERT INTO generation_run (kind, subtype, material_id, topic_id, model, requested, created_at) " +
            "VALUES ('manual', 'basic', ?, ?, 'none', 0, ?)",
        material,
        topicId,
        WHEN,
    )
    card(lastId(), topicId, chunk, title)
    run(
        "INSERT INTO study_session (started_at, ended_at, seconds, source, day, material_id, topic_id) " +
            "VALUES (?, ?, 60, 'cards', '2026-12-01', ?, ?)",
        WHEN,
        WHEN,
        material,
        topicId,
    )
    run(
        "INSERT INTO chat_message (question, answer, supported, citations_json, created_at) VALUES (?, 'r', 1, ?, ?)",
        "O que é $title?",
        """[{"chunkId":$chunk,"materialId":$material,"quote":"Texto"}]""",
        WHEN,
    )
}

private fun SQLiteConnection.card(run: Any?, topic: Any?, chunk: Any?, title: String) {
    run(
        "INSERT INTO item (run_id, kind, subtype, payload_json, status, topic_id, chunk_id, created_at, approved_at) " +
            "VALUES (?, 'card', 'basic', ?, 'approved', ?, ?, ?, ?)",
        run,
        """{"front":"$title"}""",
        topic,
        chunk,
        WHEN,
        WHEN,
    )
    val item = lastId()
    run("INSERT INTO card_state (item_id, fsrs_json, due, updated_at) VALUES (?, '{}', ?, ?)", item, WHEN, WHEN)
    run("INSERT INTO review_log (item_id, rating, reviewed_at, day) VALUES (?, 3, ?, '2026-12-01')", item, WHEN)
    run(
        "INSERT INTO attempt (item_id, answer, correct, answered_at, day) VALUES (?, 'a', 1, ?, '2026-12-01')",
        item,
        WHEN,
    )
    run(
        "INSERT INTO pretest_attempt (item_id, round_id, answer, correct, answered_at, day) " +
            "VALUES (?, 'r1', 'a', 0, ?, '2026-12-01')",
        item,
        WHEN,
    )
}

internal fun SQLiteConnection.lastId(): Any? = value("SELECT last_insert_rowid()")

/** One copy of a workspace on one device, remembering how far it has read the other. */
internal class Replica(val device: String, source: File) : AutoCloseable {
    private val folder = Files.createTempDirectory(TEMPORARY, "replica").toFile()
    val db = openDatabase(source.copyTo(File(folder, "workspace.db")))
    private val read = mutableMapOf<String, Long>()

    init {
        db.run("UPDATE sync_state SET device = ?", device)
    }

    /**
     * Takes what [other] changed since the last time. While something is left waiting for a row that the other device
     * has yet to send back, the same changes are read again the next time.
     */
    fun pull(other: Replica): Merged {
        val upTo = other.db.sequence()
        val merged = db.merge(pending(other))
        if (merged.waiting == 0) read[other.device] = upTo
        return merged
    }

    /** What [other] has to say since the last whole exchange; reading it moves nothing. */
    fun pending(other: Replica): List<Change> = other.db.changesSince(read[other.device] ?: 0)

    /** Stops the wall clock of this device at [millis], which also makes the new `uid`s repeatable. */
    fun timeIs(millis: Long) = db.run("UPDATE sync_state SET wall = ?", millis)

    /** Sets the wall clock of this device [minutes] away from the real one. */
    fun clockOff(minutes: Int) = db.run("UPDATE sync_state SET skew = ?", minutes * MINUTE)

    override fun close() {
        db.close()
        folder.deleteRecursively()
    }
}

/** Exchanges until neither side finds anything new; returns the number of rounds it took. */
internal fun settle(one: Replica, two: Replica): Int = (1..MAX_ROUNDS).first {
    listOf(one.pull(two), two.pull(one)).all { it == Merged(0, 0) }
}

private const val MAX_ROUNDS = 20
private const val MINUTE = 60_000L
internal const val KEY = "ws-1"

internal fun converted(): File = currentWorkspace().also { file -> openDatabase(file).use { it.convertForSync(KEY) } }

/** Two devices that start from the same converted workspace. */
internal fun twoDevices(block: (Replica, Replica) -> Unit) {
    val base = converted()
    try {
        Replica("pc", base).use { pc -> Replica("tablet", base).use { tablet -> block(pc, tablet) } }
    } finally {
        base.parentFile.deleteRecursively()
    }
}
