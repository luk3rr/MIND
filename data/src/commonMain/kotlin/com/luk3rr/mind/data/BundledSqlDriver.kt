/*
 * Filename: BundledSqlDriver.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement

/**
 * A SQLDelight driver over an `androidx.sqlite` connection. With the bundled SQLite every target
 * runs the same engine, with FTS5 (the SQLite of Android has none). The connection decides whether
 * the file may be written: a read-only connection refuses any write.
 *
 * SQLite is built to be used by one thread at a time on each connection, so every use of it, [close] included, is
 * exclusive: closing waits for the statement that is running, and a statement after it fails with an exception. A
 * connection closed under a running statement would end the whole process.
 */
class BundledSqlDriver(
    private val connection: SQLiteConnection,
    /** How a transaction starts; a writable connection takes the write lock up front with `BEGIN IMMEDIATE`. */
    private val beginSql: String = "BEGIN",
) : SqlDriver {
    private var transaction: Transacter.Transaction? = null

    override fun <R> executeQuery(
        identifier: Int?,
        sql: String,
        mapper: (SqlCursor) -> QueryResult<R>,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = exclusively(connection) {
        connection.prepare(sql).use { statement ->
            binders?.invoke(Binder(statement))
            mapper(StatementCursor(statement))
        }
    }

    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> = exclusively(connection) {
        connection.prepare(sql).use { statement ->
            binders?.invoke(Binder(statement))
            statement.step()
        }
        QueryResult.Value(changes())
    }

    private fun changes(): Long {
        connection.prepare("SELECT changes()").use { statement ->
            statement.step()
            return statement.getLong(0)
        }
    }

    private fun run(sql: String) {
        exclusively(connection) {
            connection.prepare(sql).use { statement ->
                statement.step()
            }
        }
    }

    override fun newTransaction(): QueryResult<Transacter.Transaction> {
        val enclosing = transaction
        val created = Transaction(enclosing)
        transaction = created
        if (enclosing == null) run(beginSql)
        return QueryResult.Value(created)
    }

    override fun currentTransaction(): Transacter.Transaction? = transaction

    override fun addListener(vararg queryKeys: String, listener: Query.Listener) = Unit

    override fun removeListener(vararg queryKeys: String, listener: Query.Listener) = Unit

    override fun notifyListeners(vararg queryKeys: String) = Unit

    override fun close() = exclusively(connection) { connection.close() }

    private inner class Transaction(override val enclosingTransaction: Transacter.Transaction?) :
        Transacter.Transaction() {
        override fun endTransaction(successful: Boolean): QueryResult<Unit> {
            if (enclosingTransaction == null) run(if (successful) "COMMIT" else "ROLLBACK")
            transaction = enclosingTransaction
            return QueryResult.Unit
        }
    }

    /** SQLDelight counts parameters from 0 and `androidx.sqlite` from 1. */
    private class Binder(private val statement: SQLiteStatement) : SqlPreparedStatement {
        override fun bindBytes(index: Int, bytes: ByteArray?) {
            if (bytes ==
                null
            ) {
                statement.bindNull(index + 1)
            } else {
                statement.bindBlob(index + 1, bytes)
            }
        }

        override fun bindLong(index: Int, long: Long?) {
            if (long == null) statement.bindNull(index + 1) else statement.bindLong(index + 1, long)
        }

        override fun bindDouble(index: Int, double: Double?) {
            if (double ==
                null
            ) {
                statement.bindNull(index + 1)
            } else {
                statement.bindDouble(index + 1, double)
            }
        }

        override fun bindString(index: Int, string: String?) {
            if (string ==
                null
            ) {
                statement.bindNull(index + 1)
            } else {
                statement.bindText(index + 1, string)
            }
        }

        override fun bindBoolean(index: Int, boolean: Boolean?) {
            bindLong(index, boolean?.let { if (it) 1L else 0L })
        }
    }

    private class StatementCursor(private val statement: SQLiteStatement) : SqlCursor {
        override fun next(): QueryResult<Boolean> = QueryResult.Value(statement.step())

        override fun getString(index: Int): String? = if (statement.isNull(index)) null else statement.getText(index)

        override fun getLong(index: Int): Long? = if (statement.isNull(index)) null else statement.getLong(index)

        override fun getBytes(index: Int): ByteArray? = if (statement.isNull(index)) null else statement.getBlob(index)

        override fun getDouble(index: Int): Double? = if (statement.isNull(index)) null else statement.getDouble(index)

        override fun getBoolean(index: Int): Boolean? =
            if (statement.isNull(index)) null else statement.getLong(index) != 0L
    }
}

/** Runs [block] while no other thread runs one for the same [monitor]; the same thread may nest them. */
internal expect fun <T> exclusively(monitor: Any, block: () -> T): T
