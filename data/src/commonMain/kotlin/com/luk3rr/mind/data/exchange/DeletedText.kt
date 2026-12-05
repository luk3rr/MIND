/*
 * Filename: DeletedText.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run

/** The rows of a table that still hold text although their deletion is at or before a position of the log. */
private class Held(val table: String, val query: String, val emptying: String)

private val HELD = listOf(
    Held(
        "chunk",
        "SELECT t.id, t.uid FROM chunk t INNER JOIN material m ON m.id = t.material_id " +
            "INNER JOIN change c ON c.entity = 'material' AND c.uid = m.uid " +
            "WHERE m.deleted_at IS NOT NULL AND c.seq <= ? AND t.text != ''",
        "UPDATE chunk SET text = '' WHERE id = ?",
    ),
    Held(
        "chat_message",
        "SELECT t.id, t.uid FROM chat_message t " +
            "INNER JOIN change c ON c.entity = 'chat_message' AND c.uid = t.uid " +
            "WHERE t.deleted_at IS NOT NULL AND c.seq <= ? " +
            "AND (t.question != '' OR t.answer != '' OR t.citations_json != '[]')",
        "UPDATE chat_message SET question = '', answer = '', citations_json = '[]' WHERE id = ?",
    ),
)

/** Empties the text of what was deleted at or before [upTo] of this log. Runs inside a transaction. */
internal fun SqlDriver.emptyDeletedText(upTo: Long) = HELD.forEach { held ->
    val found = rows(held.query, listOf(upTo)) { with(Columns(it)) { checkNotNull(long()) to checkNotNull(text()) } }
    found.forEach { (id, uid) -> unrecorded(held.table, uid) { run(held.emptying, listOf(id)) } }
}
