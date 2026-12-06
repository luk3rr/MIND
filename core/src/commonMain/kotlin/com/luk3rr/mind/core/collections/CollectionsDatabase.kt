/*
 * Filename: collections/CollectionsDatabase.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.planning.refuse
import com.luk3rr.mind.core.store.CollectionsStore
import com.luk3rr.mind.core.store.StoreFactory

private const val NEWER = "As coleções foram criadas por uma versão mais nova do MIND."
private const val OLDER =
    "As coleções são de uma versão anterior do MIND; elas são atualizadas quando a gravação está liberada."

/**
 * The `collections.db` of a data folder, kept open between actions. It is reopened when what the app may do with it
 * changes, and its version is checked every time it is opened.
 */
internal class CollectionsDatabase(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val migrations: List<String>,
    private val nowMs: Clock,
    /** Keeps a copy of the database, which has the migrations given, before the one given changes it; or throws. */
    private val keepCopy: suspend (applied: List<String>, upcoming: String) -> Unit,
) : AutoCloseable {
    private var open: CollectionsStore? = null
    private var openWritable = false

    suspend fun exists(): Boolean = factory.collectionsExists(dataDir)

    /** Makes the database when there is none yet. */
    suspend fun createIfMissing() {
        if (!exists()) factory.createCollections(dataDir, Iso.format(nowMs()))
    }

    /** The open database; refuses one of another version, bringing an older one up to date when it may be written. */
    suspend fun store(canWrite: Boolean): CollectionsStore {
        open?.takeIf { openWritable == canWrite }?.let { return it }
        close()
        val applied = applied()
        if (applied.any { it !in migrations }) refuse(ErrorCode.ARCHIVE_INCOMPATIBLE, NEWER)
        val upcoming = migrations.firstOrNull { it !in applied }
        if (upcoming != null) {
            if (!canWrite) refuse(ErrorCode.ARCHIVE_INCOMPATIBLE, OLDER)
            keepCopy(applied, upcoming)
            factory.migrateCollections(dataDir, Iso.format(nowMs()))
        }
        return factory.openCollections(dataDir, canWrite).also {
            open = it
            openWritable = canWrite
        }
    }

    /** The migrations a database has, read without being able to change it. */
    suspend fun applied(): List<String> = factory.openCollections(dataDir, writable = false).use {
        it.appliedMigrations()
    }

    override fun close() {
        open?.close()
        open = null
    }
}
