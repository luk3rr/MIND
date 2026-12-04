/*
 * Filename: LargeWorkspace.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import java.io.File

/** The size of the fictitious workspace: some years of heavy use. */
internal const val MATERIALS = 100
internal const val CHUNKS = 30_000
internal const val RUNS = 600
internal const val ITEMS = 12_000
internal const val REVIEWS = 120_000
internal const val ATTEMPTS = 30_000
private const val SESSIONS = 3_000
private const val ANSWERS = 1_000

private const val AT = "'2026-12-01T10:00:00.000Z'"

/** `n` counts from 1 to [rows]. */
private fun SQLiteConnection.fill(rows: Int, insert: String) =
    run("WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < $rows) $insert FROM s")

private fun SQLiteConnection.library() {
    fill(
        MATERIALS,
        "INSERT INTO material (id, title, kind, filename, stored_path, created_at) " +
            "SELECT 100 + n, 'Material ' || n, 'pdf', 'a.pdf', 'a', $AT",
    )
    fill(
        CHUNKS,
        "INSERT INTO chunk (material_id, ordinal, page, text) " +
            "SELECT 101 + n % $MATERIALS, n, n / 100, replace(hex(zeroblob(100)), '00', 'texto ' || n || ' ')",
    )
    fill(
        RUNS,
        "INSERT INTO generation_run (id, kind, subtype, material_id, model, requested, status, created_at) " +
            "SELECT 100 + n, 'card', 'basic', 101 + n % $MATERIALS, 'none', 20, 'done', $AT",
    )
}

private fun SQLiteConnection.study() {
    fill(
        ITEMS,
        "INSERT INTO item (id, run_id, kind, subtype, payload_json, status, chunk_id, created_at, approved_at) " +
            "SELECT 100 + n, 101 + n % $RUNS, 'card', 'basic', " +
            "'{\"front\":\"' || hex(zeroblob(60)) || '\",\"back\":\"' || hex(zeroblob(120)) || '\"}', 'approved', " +
            "2 + n % $CHUNKS, $AT, $AT",
    )
    fill(
        ITEMS,
        "INSERT INTO card_state (item_id, fsrs_json, due, updated_at) SELECT 100 + n, hex(zeroblob(60)), $AT, $AT",
    )
    fill(
        REVIEWS,
        "INSERT INTO review_log (item_id, rating, reviewed_at, previous_state_json, day) " +
            "SELECT 101 + n % $ITEMS, 3, $AT, hex(zeroblob(90)), '2026-12-01'",
    )
    fill(
        ATTEMPTS,
        "INSERT INTO attempt (item_id, answer, correct, answered_at, day) " +
            "SELECT 101 + n % $ITEMS, 'a', 1, $AT, '2026-12-01'",
    )
    fill(
        SESSIONS,
        "INSERT INTO study_session (started_at, ended_at, seconds, source, day) " +
            "SELECT $AT, $AT, 600, 'cards', '2026-12-01'",
    )
    fill(
        ANSWERS,
        "INSERT INTO chat_message (question, answer, supported, citations_json, created_at) " +
            "SELECT 'p' || n, hex(zeroblob(400)), 1, '[{\"chunkId\":' || (2 + n) || ',\"materialId\":101}]', $AT",
    )
}

/** A large fictitious workspace in the current format. */
internal fun largeWorkspace(): File = currentWorkspace().also { file ->
    openDatabase(file).use { db ->
        db.transaction {
            db.library()
            db.study()
        }
    }
}

/** What an evening of study leaves: ratings on many cards and a few new ones. */
internal fun SQLiteConnection.evening() = transaction {
    repeat(RATED) { review(101 + it, "noite $it") }
    generate(NEW_CARDS)
}

/** A new material, imported and turned into cards. */
internal fun SQLiteConnection.importMaterial() = transaction {
    run("INSERT INTO material (title, kind, filename, stored_path, created_at) VALUES ('novo', 'pdf', 'n', 'n', $AT)")
    val material = lastId()
    fill(
        NEW_CHUNKS,
        "INSERT INTO chunk (material_id, ordinal, text) " +
            "SELECT $material, n, replace(hex(zeroblob(100)), '00', 'novo ' || n || ' ')",
    )
    generate(NEW_CARDS * 4)
}

private const val RATED = 200
private const val NEW_CARDS = 25
private const val NEW_CHUNKS = 600
