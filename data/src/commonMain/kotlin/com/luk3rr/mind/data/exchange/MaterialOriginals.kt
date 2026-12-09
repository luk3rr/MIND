/*
 * Filename: MaterialOriginals.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.sync.CachedOriginal
import com.luk3rr.mind.core.sync.OriginalRow
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.run

/** The originals every material names, the deleted ones too: their files are removed from the other devices. */
internal fun SqlDriver.originalRows(): List<OriginalRow> = rows(
    "SELECT uid, id, title, stored_path, file_sha256, file_size, deleted_at IS NOT NULL FROM material " +
        "WHERE uid IS NOT NULL ORDER BY id",
) {
    with(Columns(it)) {
        OriginalRow(
            uid = checkNotNull(text()),
            materialId = checkNotNull(int()),
            title = checkNotNull(text()),
            storedPath = checkNotNull(text()),
            sha256 = text(),
            size = long(),
            deleted = long() == 1L,
        )
    }
}

/** Writes the hash and size of an original in a live row that still names [storedPath]; whether the row changed. */
internal fun SqlDriver.setOriginal(uid: String, storedPath: String, sha256: String, size: Long): Boolean {
    run(
        "UPDATE material SET file_sha256 = ?, file_size = ? WHERE uid = ? AND stored_path = ? " +
            "AND deleted_at IS NULL AND (file_sha256 IS NOT ? OR file_size IS NOT ?)",
        listOf(sha256, size, uid, storedPath, sha256, size),
    )
    return rows("SELECT changes()") { Columns(it).long() }.single() == 1L
}

internal fun SqlDriver.cachedOriginals(): Map<String, CachedOriginal> =
    rows("SELECT stored_path, sha256, size, modified_ms FROM original_local") {
        with(Columns(it)) {
            CachedOriginal(checkNotNull(text()), checkNotNull(text()), checkNotNull(long()), checkNotNull(long()))
        }
    }.associateBy { it.storedPath }

internal fun SqlDriver.cacheOriginal(original: CachedOriginal) = run(
    "INSERT OR REPLACE INTO original_local (stored_path, sha256, size, modified_ms) VALUES (?, ?, ?, ?)",
    listOf(original.storedPath, original.sha256, original.size, original.modifiedMs),
)
