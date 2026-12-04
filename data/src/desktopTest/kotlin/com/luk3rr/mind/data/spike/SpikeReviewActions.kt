/*
 * Filename: SpikeReviewActions.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import com.luk3rr.mind.data.BundledSqlDriver
import com.luk3rr.mind.data.SqlReviewWriter

private const val MOMENT = "2026-12-02T10:00:00.000Z"

private fun SQLiteConnection.reviewer() = SqlReviewWriter(BundledSqlDriver(this))

/** A generation that left [drafts] items waiting for review; returns their local numbers. */
internal fun SQLiteConnection.generate(drafts: Int): List<Int> {
    run(
        "INSERT INTO generation_run (kind, subtype, model, requested, generated, status, created_at) " +
            "VALUES ('card', 'basic', 'none', ?, ?, 'done', ?)",
        drafts,
        drafts,
        MOMENT,
    )
    val runId = lastId()
    return List(drafts) {
        run(
            "INSERT INTO item (run_id, kind, subtype, payload_json, created_at) VALUES (?, 'card', 'basic', ?, ?)",
            runId,
            """{"front":"rascunho $it"}""",
            MOMENT,
        )
        (lastId() as Long).toInt()
    }
}

private fun SQLiteConnection.item(id: Int): Row = rows("SELECT * FROM item WHERE id = ?", id).single()

private fun Row.number(column: String) = (getValue(column) as Long).toInt()

/** Approves a draft with the writes of the app. */
internal fun SQLiteConnection.approve(id: Int) {
    val item = item(id)
    if (item["status"] != "draft") return
    reviewer().setItemStatus(id, "approved", MOMENT)
    reviewer().bumpRun(item.number("run_id"), 1, if (item.number("edited") != 0) 0 else 1, 0)
}

/** Discards a draft or an approved item with the writes of the app. */
internal fun SQLiteConnection.discard(id: Int) {
    val item = item(id)
    if (item["status"] == "discarded") return
    reviewer().setItemStatus(id, "discarded", null)
    if (item["status"] == "draft") reviewer().bumpRun(item.number("run_id"), 0, 0, 1)
}

/** Takes a discarded item back with the writes of the app. */
internal fun SQLiteConnection.recover(id: Int) {
    val item = item(id)
    if (item["status"] != "discarded") return
    val draft = item["approved_at"] == null
    reviewer().setItemStatus(id, if (draft) "draft" else "approved", null)
    if (draft) reviewer().bumpRun(item.number("run_id"), 0, 0, -1)
}

internal fun SQLiteConnection.rewrite(id: Int, text: String) = reviewer().updateItem(id, """{"front":"$text"}""", null)
