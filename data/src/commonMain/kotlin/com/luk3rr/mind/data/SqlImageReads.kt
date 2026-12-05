/*
 * Filename: SqlImageReads.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.ImageReads
import com.luk3rr.mind.core.store.ImageRow
import com.luk3rr.mind.core.store.ImageWriter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val IMAGE_COLUMNS = "SELECT hash, ext, mime, bytes, width, height, animated FROM live_image AS image "

private fun imageOf(cursor: SqlCursor): ImageRow = with(Columns(cursor)) {
    ImageRow(
        checkNotNull(text()),
        checkNotNull(text()),
        checkNotNull(text()),
        checkNotNull(int()),
        checkNotNull(int()),
        checkNotNull(int()),
        checkNotNull(int()) != 0,
    )
}

/** The reads of the stored pictures; one connection, so every call takes the [lock]. */
internal class SqlImageReads(private val driver: SqlDriver, private val lock: Mutex) : ImageReads {
    override suspend fun imageRow(hash: String): ImageRow? = lock.withLock {
        driver.rows(IMAGE_COLUMNS + "WHERE hash = ?", listOf(hash), ::imageOf).firstOrNull()
    }

    override suspend fun allImages(): List<ImageRow> = lock.withLock {
        driver.rows(IMAGE_COLUMNS + "ORDER BY hash", map = ::imageOf)
    }

    override suspend fun itemPayloads(): List<String> = lock.withLock {
        driver.rows("SELECT payload_json FROM live_item AS item") { checkNotNull(Columns(it).text()) }
    }
}

/** The writes of the stored pictures, inside the transaction the store opens. */
internal class SqlImageWriter(private val driver: SqlDriver) : ImageWriter {
    override fun insertImage(row: ImageRow, createdAt: String) {
        driver.run(
            "INSERT INTO image (hash, ext, mime, bytes, width, height, animated, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (hash) DO UPDATE SET ext = excluded.ext, " +
                "mime = excluded.mime, bytes = excluded.bytes, width = excluded.width, height = excluded.height, " +
                "animated = excluded.animated, created_at = excluded.created_at, deleted_at = NULL " +
                "WHERE image.deleted_at IS NOT NULL",
            listOf(
                row.hash,
                row.ext,
                row.mime,
                row.bytes,
                row.width,
                row.height,
                if (row.animated) 1 else 0,
                createdAt,
            ),
        )
    }

    override fun deleteImage(hash: String) {
        driver.markDeleted("image", "hash = ?", listOf(hash))
    }
}
