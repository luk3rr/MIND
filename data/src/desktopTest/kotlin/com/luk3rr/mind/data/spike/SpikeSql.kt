/*
 * Filename: SpikeSql.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

internal typealias Row = Map<String, Any?>

private fun SQLiteStatement.bind(args: Array<out Any?>) = args.forEachIndexed { index, value ->
    when (value) {
        null -> bindNull(index + 1)
        is Long -> bindLong(index + 1, value)
        is Int -> bindLong(index + 1, value.toLong())
        is Double -> bindDouble(index + 1, value)
        else -> bindText(index + 1, value.toString())
    }
}

private fun SQLiteStatement.value(index: Int): Any? = when (getColumnType(index)) {
    SQLITE_DATA_NULL -> null
    SQLITE_DATA_INTEGER -> getLong(index)
    else -> getText(index)
}

/** Runs a statement that returns nothing. */
internal fun SQLiteConnection.run(sql: String, vararg args: Any?) {
    prepare(sql).use {
        it.bind(args)
        it.step()
    }
}

/** The rows of a query, each as column name to value. Blobs are not used by the synced tables. */
internal fun SQLiteConnection.rows(sql: String, vararg args: Any?): List<Row> = prepare(sql).use { statement ->
    statement.bind(args)
    buildList {
        while (statement.step()) {
            add((0 until statement.getColumnCount()).associate { statement.getColumnName(it) to statement.value(it) })
        }
    }
}

/** The single value of a query, or `null` when it returns no row. */
internal fun SQLiteConnection.value(sql: String, vararg args: Any?): Any? =
    rows(sql, *args).firstOrNull()?.values?.first()

internal fun <T> SQLiteConnection.transaction(block: () -> T): T {
    run("BEGIN IMMEDIATE")
    var done = false
    try {
        return block().also {
            run("COMMIT")
            done = true
        }
    } finally {
        if (!done) run("ROLLBACK")
    }
}
