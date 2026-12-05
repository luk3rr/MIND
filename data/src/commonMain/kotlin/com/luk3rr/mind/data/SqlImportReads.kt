/*
 * Filename: SqlImportReads.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.ImportReads
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The reads of the import; one connection, so every call takes the [lock]. */
internal class SqlImportReads(private val driver: SqlDriver, private val lock: Mutex) : ImportReads {
    override suspend fun payloadsOfKind(kind: String): List<String> = lock.withLock {
        driver.rows(
            "SELECT payload_json FROM live_item AS item WHERE kind = ? AND status != 'discarded'",
            listOf(kind),
        ) {
            checkNotNull(Columns(it).text())
        }
    }
}
