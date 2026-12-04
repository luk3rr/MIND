/*
 * Filename: SpikeActions.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection

/** Rates a card with the same writes as the app; [tag] stands for the schedule that the rating produced. */
internal fun SQLiteConnection.review(item: Any?, tag: String) {
    val previous = value("SELECT fsrs_json FROM card_state WHERE item_id = ?", item)
    run(
        "INSERT OR REPLACE INTO card_state (item_id, fsrs_json, due, updated_at) VALUES (?, ?, ?, ?)",
        item,
        tag,
        tag,
        tag,
    )
    run(
        "INSERT INTO review_log (item_id, rating, reviewed_at, previous_state_json, day) " +
            "VALUES (?, 3, ?, ?, '2026-12-02')",
        item,
        tag,
        previous,
    )
}

/** Takes back the last rating as the app does today: the review with the highest local number. */
internal fun SQLiteConnection.undoLastReview() {
    val last = rows("SELECT * FROM review_log ORDER BY id DESC LIMIT 1").firstOrNull() ?: return
    val item = last["item_id"]
    val previous = last["previous_state_json"]
    if (previous == null) {
        run("DELETE FROM card_state WHERE item_id = ?", item)
    } else {
        run("UPDATE card_state SET fsrs_json = ?, due = ? WHERE item_id = ?", previous, previous, item)
    }
    run("DELETE FROM review_log WHERE id = ?", last["id"])
}

internal const val FIRST_CARD = "(SELECT MIN(id) FROM item)"

internal fun SQLiteConnection.firstCard(): Any? = value("SELECT $FIRST_CARD")

internal fun SQLiteConnection.schedule(): Any? = value("SELECT fsrs_json FROM card_state WHERE item_id = $FIRST_CARD")

/** The tags of the ratings of the first card, whatever the order they arrived in. */
internal fun SQLiteConnection.history(): List<Any?> =
    rows("SELECT reviewed_at FROM review_log WHERE item_id = $FIRST_CARD ORDER BY reviewed_at")
        .map { it["reviewed_at"] }
