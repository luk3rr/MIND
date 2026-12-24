/*
 * Filename: SqlLibrary.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import com.luk3rr.mind.core.store.ChunkRow
import com.luk3rr.mind.core.store.FolderRow
import com.luk3rr.mind.core.store.InkRow
import com.luk3rr.mind.core.store.JobRow
import com.luk3rr.mind.core.store.LibraryReads
import com.luk3rr.mind.core.store.LibraryWriter
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.SearchRow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val MATERIAL_COLUMNS =
    "SELECT m.id, m.title, m.kind, m.filename, m.stored_path, m.status, m.page_count, m.char_count, " +
        "m.ocr_confidence, m.job_id, m.error_code, m.error_detail, m.source_url, m.subject_user, " +
        "m.subject_inferred, m.analyzed_at, m.created_at, " +
        "ij.state, ij.progress, ij.error_code, ij.error_detail, " +
        "aj.state, aj.progress, aj.error_code, aj.error_detail, " +
        "(SELECT COUNT(*) FROM live_chunk c WHERE c.material_id = m.id), " +
        "CASE WHEN EXISTS (SELECT 1 FROM live_material_folder f WHERE f.id = m.folder_id) THEN m.folder_id END " +
        "FROM live_material m LEFT JOIN job ij ON ij.id = m.job_id LEFT JOIN job aj ON aj.id = m.analysis_job_id "

private const val CHUNK_COLUMNS =
    "SELECT id, material_id, ordinal, page, section, text, role, starts_unit, unit FROM live_chunk AS chunk "

private fun SqlPreparedStatement.bind(index: Int, value: Any?) {
    when (value) {
        null -> bindString(index, null)
        is String -> bindString(index, value)
        is Int -> bindLong(index, value.toLong())
        is Long -> bindLong(index, value)
        is Double -> bindDouble(index, value)
        else -> error("cannot bind $value")
    }
}

/** Runs a query with plain SQL and maps every row. */
internal fun <T> SqlDriver.rows(sql: String, params: List<Any?> = emptyList(), map: (SqlCursor) -> T): List<T> =
    executeQuery(
        null,
        sql,
        { cursor ->
            val out = mutableListOf<T>()
            while (cursor.next().value) out += map(cursor)
            QueryResult.Value(out)
        },
        params.size,
        { params.forEachIndexed { index, value -> bind(index, value) } },
    ).value

internal fun SqlDriver.run(sql: String, params: List<Any?> = emptyList()) {
    execute(null, sql, params.size) { params.forEachIndexed { index, value -> bind(index, value) } }
}

/** A row of `ink` or `book_ink`, selected as `uid, page, data, created_at, deleted_at`. */
internal fun inkRow(columns: Columns) = with(columns) {
    InkRow(checkNotNull(text()), checkNotNull(int()), checkNotNull(text()), checkNotNull(text()), text())
}

/** Reads the columns of a row one after the other, so the order of the query is written only once. */
internal class Columns(private val cursor: SqlCursor) {
    private var next = 0

    fun int(): Int? = cursor.getLong(next++)?.toInt()

    fun long(): Long? = cursor.getLong(next++)

    fun text(): String? = cursor.getString(next++)

    fun real(): Double? = cursor.getDouble(next++)

    /** A joined job: four columns, all `null` when the row has no job. */
    fun job(): JobRow? {
        val state = text()
        val progress = real()
        val code = text()
        val detail = text()
        return state?.let { JobRow(it, progress ?: 0.0, code, detail) }
    }
}

private fun materialOf(cursor: SqlCursor): MaterialRow = with(Columns(cursor)) {
    MaterialRow(
        id = checkNotNull(int()),
        title = checkNotNull(text()),
        kind = checkNotNull(text()),
        filename = checkNotNull(text()),
        storedPath = checkNotNull(text()),
        status = checkNotNull(text()),
        pageCount = int(),
        charCount = int(),
        ocrConfidence = real(),
        jobId = int(),
        errorCode = text(),
        errorDetail = text(),
        sourceUrl = text(),
        subjectUser = text(),
        subjectInferred = text(),
        analyzedAt = text(),
        createdAt = checkNotNull(text()),
        importJob = job(),
        analysisJob = job(),
        chunkCount = checkNotNull(int()),
        folderId = int(),
    )
}

private fun chunkOf(cursor: SqlCursor): ChunkRow = with(Columns(cursor)) {
    ChunkRow(
        id = checkNotNull(int()),
        materialId = checkNotNull(int()),
        ordinal = checkNotNull(int()),
        page = int(),
        section = text(),
        text = checkNotNull(text()),
        role = text(),
        startsUnit = int(),
        unit = int(),
    )
}

/** `role` is a role name, `none` for chunks with no role, or `null` for every chunk. */
private fun roleClause(role: String?): Pair<String, List<Any?>> = when (role) {
    null -> "" to emptyList()
    "none" -> " AND role IS NULL" to emptyList()
    else -> " AND role = ?" to listOf(role)
}

/** The reads of the library over the bundled SQLite; one connection, so every call takes the [lock]. */
@Suppress("TooManyFunctions") // one function for each read of the library
internal class SqlLibraryReads(private val driver: SqlDriver, private val lock: Mutex) : LibraryReads {
    override suspend fun inkOf(materialId: Int): List<InkRow> = lock.withLock {
        driver.rows(
            "SELECT uid, page, data, created_at, deleted_at FROM ink WHERE material_id = ? ORDER BY created_at, uid",
            listOf(materialId),
        ) { inkRow(Columns(it)) }
    }

    override suspend fun materials(): List<MaterialRow> = lock.withLock {
        withTags(driver.rows(MATERIAL_COLUMNS + "ORDER BY m.id DESC", map = ::materialOf))
    }

    /** The rows with their tags, from one read of the tags of every material. */
    private fun withTags(rows: List<MaterialRow>, only: Int? = null): List<MaterialRow> {
        val where = if (only == null) "" else "WHERE material_id = $only "
        val tags = driver.rows(
            "SELECT material_id, title FROM live_material_tag ${where}ORDER BY lower(title), title",
        ) {
            with(Columns(it)) { checkNotNull(int()) to checkNotNull(text()) }
        }.groupBy({ it.first }, { it.second })
        return rows.map { it.copy(tags = tags[it.id].orEmpty()) }
    }

    override suspend fun folders(): List<FolderRow> = lock.withLock {
        driver.rows(
            "SELECT f.id, f.name, (SELECT COUNT(*) FROM live_material m WHERE m.folder_id = f.id) " +
                "FROM live_material_folder f ORDER BY lower(f.name), f.name",
        ) { with(Columns(it)) { FolderRow(checkNotNull(int()), checkNotNull(text()), checkNotNull(int())) } }
    }

    override suspend fun activeJobs(): List<Int> = lock.withLock {
        driver.rows("SELECT id FROM job WHERE state IN ('queued', 'running') ORDER BY id") {
            checkNotNull(Columns(it).int())
        }
    }

    override suspend fun material(id: Int): MaterialRow? = lock.withLock {
        withTags(driver.rows(MATERIAL_COLUMNS + "WHERE m.id = ?", listOf(id), ::materialOf), only = id).firstOrNull()
    }

    override suspend fun chunks(materialId: Int, offset: Int, limit: Int, role: String?): List<ChunkRow> =
        lock.withLock {
            val (clause, extra) = roleClause(role)
            driver.rows(
                CHUNK_COLUMNS + "WHERE material_id = ?$clause ORDER BY ordinal LIMIT ? OFFSET ?",
                listOf<Any?>(materialId) + extra + listOf(limit, offset),
                ::chunkOf,
            )
        }

    override suspend fun chunkCount(materialId: Int, role: String?): Int = lock.withLock {
        val (clause, extra) = roleClause(role)
        driver.rows(
            "SELECT COUNT(*) FROM live_chunk AS chunk WHERE material_id = ?$clause",
            listOf<Any?>(materialId) + extra,
        ) { checkNotNull(Columns(it).int()) }.first()
    }

    override suspend fun chunkOffset(materialId: Int, chunkId: Int): Int? = lock.withLock {
        val target = driver.rows("SELECT material_id, ordinal FROM live_chunk AS chunk WHERE id = ?", listOf(chunkId)) {
            with(Columns(it)) { checkNotNull(int()) to checkNotNull(int()) }
        }.firstOrNull()
        if (target == null || target.first != materialId) {
            null
        } else {
            driver.rows(
                "SELECT COUNT(*) FROM live_chunk AS chunk WHERE material_id = ? AND ordinal < ?",
                listOf(materialId, target.second),
            ) { checkNotNull(Columns(it).int()) }.first()
        }
    }

    override suspend fun chunk(id: Int): ChunkRow? = lock.withLock {
        driver.rows(CHUNK_COLUMNS + "WHERE id = ?", listOf(id), ::chunkOf).firstOrNull()
    }

    override suspend fun search(match: String, limit: Int): List<SearchRow> = found(match, limit, null)

    override suspend fun searchIn(match: String, limit: Int, materialIds: Set<Int>): List<SearchRow> =
        if (materialIds.isEmpty()) emptyList() else found(match, limit, materialIds)

    private suspend fun found(match: String, limit: Int, only: Set<Int>?): List<SearchRow> = lock.withLock {
        val inside = only?.let { "AND c.material_id IN (${it.joinToString()}) " }.orEmpty()
        driver.rows(
            "SELECT c.id, c.material_id, m.title, c.page, c.section, c.text, bm25(chunk_fts) AS rank " +
                "FROM chunk_fts JOIN live_chunk c ON c.id = chunk_fts.rowid " +
                "JOIN live_material m ON m.id = c.material_id " +
                "WHERE chunk_fts MATCH ? ${inside}ORDER BY rank LIMIT ?",
            listOf(match, limit),
        ) {
            with(Columns(it)) {
                SearchRow(
                    chunkId = checkNotNull(int()),
                    materialId = checkNotNull(int()),
                    materialTitle = checkNotNull(text()),
                    page = int(),
                    section = text(),
                    text = checkNotNull(text()),
                    rank = checkNotNull(real()),
                )
            }
        }
    }
}

/** The columns of a chunk that the numbering of the units looks at. */
private class UnitRow(val id: Int, val role: String?, val startsUnit: Int?, val unit: Int?)

/** The writes of the library, inside the transaction the store opens. */
internal class SqlLibraryWriter(private val driver: SqlDriver) : LibraryWriter {
    override fun saveInk(materialId: Int, rows: List<InkRow>) {
        rows.forEach {
            driver.run(
                "INSERT INTO ink (uid, material_id, page, data, created_at, deleted_at) VALUES (?, ?, ?, ?, ?, ?) " +
                    "ON CONFLICT (uid) DO UPDATE SET data = excluded.data, deleted_at = excluded.deleted_at",
                listOf(it.uid, materialId, it.page, it.data, it.createdAt, it.deletedAt),
            )
        }
    }

    override fun renameMaterial(id: Int, title: String) {
        driver.run("UPDATE material SET title = ? WHERE id = ?", listOf(title, id))
        driver.run(
            "UPDATE item SET source_title = ? " +
                "WHERE chunk_id IN (SELECT id FROM live_chunk WHERE material_id = ?) " +
                "OR run_id IN (SELECT id FROM live_generation_run WHERE material_id = ?)",
            listOf(title, id, id),
        )
    }

    override fun setSubject(id: Int, subject: String?) {
        driver.run("UPDATE material SET subject_user = ? WHERE id = ?", listOf(subject, id))
    }

    override fun updateChunk(id: Int, role: String?, startsUnit: Int?) {
        val sets = listOfNotNull(role?.let { "role = ?" }, startsUnit?.let { "starts_unit = ?" })
        if (sets.isEmpty()) return
        driver.run("UPDATE chunk SET ${sets.joinToString(", ")} WHERE id = ?", listOfNotNull(role, startsUnit) + id)
    }

    override fun renumberUnits(materialId: Int) {
        val rows = driver.rows(
            "SELECT id, role, starts_unit, unit FROM live_chunk AS chunk WHERE material_id = ? ORDER BY ordinal",
            listOf(materialId),
        ) { with(Columns(it)) { UnitRow(checkNotNull(int()), text(), int(), int()) } }
        var unit = 0
        rows.forEachIndexed { position, row ->
            // A chunk with no role is a unit of its own, as in the analysis.
            if (position == 0 || row.startsUnit == 1 || row.role == null) unit += 1
            if (row.unit != unit || (position == 0 && row.startsUnit != 1)) {
                if (position == 0) {
                    driver.run("UPDATE chunk SET unit = ?, starts_unit = 1 WHERE id = ?", listOf(unit, row.id))
                } else {
                    driver.run("UPDATE chunk SET unit = ? WHERE id = ?", listOf(unit, row.id))
                }
            }
        }
    }

    override fun deleteMaterial(id: Int) {
        driver.markDeleted("material", "id = ?", listOf(id))
    }

    override fun insertFolder(name: String): Int {
        driver.run("INSERT INTO material_folder (name) VALUES (?)", listOf(name))
        return driver.rows("SELECT id FROM live_material_folder WHERE name = ?", listOf(name)) {
            checkNotNull(Columns(it).int())
        }.single()
    }

    override fun renameFolder(id: Int, name: String) {
        driver.run("UPDATE material_folder SET name = ? WHERE id = ?", listOf(name, id))
    }

    override fun deleteFolder(id: Int) {
        driver.run("UPDATE material SET folder_id = NULL WHERE folder_id = ?", listOf(id))
        driver.markDeleted("material_folder", "id = ?", listOf(id))
    }

    override fun moveMaterials(ids: List<Int>, folderId: Int?) {
        ids.forEach {
            driver.run(
                "UPDATE material SET folder_id = ? WHERE id = ? AND folder_id IS NOT ?",
                listOf(folderId, it, folderId),
            )
        }
    }

    override fun changeTags(materialId: Int, add: List<String>, remove: List<String>) {
        val at = driver.writeTime()
        add.forEach { title ->
            driver.run(
                "INSERT INTO material_tag (uid, material_id, title, created_at) VALUES " +
                    "((SELECT uid FROM live_material WHERE id = ?) || ':' || ?, ?, ?, ?) " +
                    "ON CONFLICT (uid) DO UPDATE SET deleted_at = NULL, title = excluded.title " +
                    "WHERE material_tag.deleted_at IS NOT NULL",
                listOf(materialId, title.lowercase(), materialId, title, at),
            )
        }
        remove.forEach { title ->
            driver.markDeleted(
                "material_tag",
                "uid = (SELECT uid FROM live_material WHERE id = ?) || ':' || ?",
                listOf(materialId, title.lowercase()),
            )
        }
    }
}
