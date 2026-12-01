/*
 * Filename: SqlImageReads.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.ImageReads
import com.luk3rr.mind.core.store.ImageRow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The reads of the stored pictures; one connection, so every call takes the [lock]. */
internal class SqlImageReads(private val driver: SqlDriver, private val lock: Mutex) : ImageReads {
    override suspend fun imageRow(hash: String): ImageRow? = lock.withLock {
        driver.rows("SELECT hash, ext, mime, bytes, width, height FROM image WHERE hash = ?", listOf(hash)) {
            with(Columns(it)) {
                ImageRow(
                    checkNotNull(text()),
                    checkNotNull(text()),
                    checkNotNull(text()),
                    checkNotNull(int()),
                    checkNotNull(int()),
                    checkNotNull(int()),
                )
            }
        }.firstOrNull()
    }
}
