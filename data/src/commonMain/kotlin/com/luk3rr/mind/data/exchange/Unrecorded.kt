/*
 * Filename: Unrecorded.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run

/**
 * Writes to the row [uid] of [table] leaving its record of change as it was: for what every device does by itself, so
 * nothing of it has to travel. Runs inside a transaction.
 */
internal fun SqlDriver.unrecorded(table: String, uid: String, write: SqlDriver.() -> Unit) {
    val noted = rows("SELECT seq, stamp, device FROM change WHERE entity = ? AND uid = ?", listOf(table, uid)) {
        with(Columns(it)) { listOf(long(), long(), text()) }
    }.firstOrNull()
    write()
    run("DELETE FROM change WHERE entity = ? AND uid = ?", listOf(table, uid))
    if (noted != null) {
        run("INSERT INTO change (entity, uid, seq, stamp, device) VALUES (?, ?, ?, ?, ?)", listOf(table, uid) + noted)
    }
}
