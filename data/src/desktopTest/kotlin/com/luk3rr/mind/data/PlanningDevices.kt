/*
 * Filename: PlanningDevices.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File

/** Every synced table of `planning.db`. */
internal val PLANNING_TABLES =
    listOf("subject", "lane", "task", "marker", "task_marker", "task_tag", "queue", "task_event")

internal fun <T> planningDb(dir: File, block: (SQLiteConnection) -> T): T =
    BundledSQLiteDriver().open(File(dir, "planning.db").absolutePath).use(block)

/** Every row of a query as the text of its columns. */
internal fun SQLiteConnection.texts(sql: String, vararg params: String): List<List<String?>> =
    prepare(sql).use { query ->
        params.forEachIndexed { index, value -> query.bindText(index + 1, value) }
        buildList {
            while (query.step()) {
                add(List(query.getColumnCount()) { if (query.isNull(it)) null else query.getText(it) })
            }
        }
    }

private fun SQLiteConnection.run(sql: String, values: List<String?>) = prepare(sql).use { statement ->
    values.forEachIndexed { index, value ->
        if (value == null) statement.bindNull(index + 1) else statement.bindText(index + 1, value)
    }
    statement.step()
}

/**
 * What the format has to allow once synchronization exists, written only for the test: [to] asks [from] for what came
 * after [seen] in its order, and keeps a row when its change is newer than the one it has, by stamp and then device.
 * Returns the new place to ask from.
 */
internal fun deliver(from: File, to: File, seen: Long): Long = planningDb(from) { source ->
    planningDb(to) { target ->
        target.execSQL("BEGIN IMMEDIATE")
        var cursor = seen
        val changes = source.texts("SELECT seq, entity, uid, stamp, device FROM change WHERE seq > $seen ORDER BY seq")
        for (change in changes.map { it.map(::checkNotNull) }) {
            cursor = change[0].toLong()
            val (entity, uid, stamp) = change.drop(1)
            val device = change.last()
            val own = target.texts("SELECT stamp, device FROM change WHERE entity = ? AND uid = ?", entity, uid)
                .firstOrNull()?.let { checkNotNull(it[0]).toLong() to checkNotNull(it[1]) }
            val newer = own == null || stamp.toLong() > own.first ||
                (stamp.toLong() == own.first && device > own.second)
            if (newer) apply(source, target, entity, uid, stamp.toLong(), device)
        }
        target.execSQL("COMMIT")
        cursor
    }
}

private fun apply(
    source: SQLiteConnection,
    target: SQLiteConnection,
    entity: String,
    uid: String,
    stamp: Long,
    device: String,
) {
    val columns = source.texts("SELECT name FROM pragma_table_info('$entity')").map { checkNotNull(it[0]) }
    val row = source.texts("SELECT ${columns.joinToString()} FROM $entity WHERE uid = ?", uid).single()
    val others = columns.filter { it != "uid" }
    target.run(
        "INSERT INTO $entity (${columns.joinToString()}) VALUES (${columns.joinToString { "?" }}) " +
            "ON CONFLICT (uid) DO UPDATE SET ${others.joinToString { "$it = excluded.$it" }}",
        row,
    )
    // The change keeps where and when it was made; only its place in this database's order is new.
    target.run("UPDATE change SET stamp = $stamp, device = ? WHERE entity = ? AND uid = ?", listOf(device, entity, uid))
    target.execSQL("UPDATE writer SET last_stamp = max(last_stamp, $stamp)")
}

/** The synced content of a planning database, to compare devices. */
internal fun contentOf(dir: File): List<String> = planningDb(dir) { database ->
    PLANNING_TABLES.flatMap { table ->
        database.texts("SELECT * FROM $table ORDER BY uid").map { "$table ${it.joinToString("|")}" }
    } +
        database.texts("SELECT entity, uid, stamp, device FROM change ORDER BY entity, uid").map {
            it.joinToString("|")
        }
}

internal data class Change(val seq: Long, val entity: String, val stamp: Long, val device: String)

/** The changes noted in a planning database, in its order. */
internal fun changesOf(dir: File): List<Change> = planningDb(dir) { database ->
    database.texts("SELECT seq, entity, stamp, device FROM change ORDER BY seq").map {
        Change(checkNotNull(it[0]).toLong(), checkNotNull(it[1]), checkNotNull(it[2]).toLong(), checkNotNull(it[3]))
    }
}
