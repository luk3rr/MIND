/*
 * Filename: acervo/AcervoDatabase.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.acervo

import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.planning.refuse
import com.luk3rr.mind.core.store.AcervoStore
import com.luk3rr.mind.core.store.StoreFactory

private const val NEWER = "O acervo foi criado por uma versão mais nova do MIND."
private const val OLDER =
    "O acervo é de uma versão anterior do MIND; ele é atualizado quando a gravação está liberada."

/**
 * The `acervo.db` of a data folder, kept open between actions. It is reopened when what the app may do with it
 * changes, and its version is checked every time it is opened.
 */
internal class AcervoDatabase(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val migrations: List<String>,
    private val nowMs: Clock,
) : AutoCloseable {
    private var open: AcervoStore? = null
    private var openWritable = false

    suspend fun exists(): Boolean = factory.acervoExists(dataDir)

    /** Makes the database when there is none yet. */
    suspend fun createIfMissing() {
        if (!exists()) factory.createAcervo(dataDir, Iso.format(nowMs()))
    }

    /** The open database; refuses one of another version, bringing an older one up to date when it may be written. */
    suspend fun store(canWrite: Boolean): AcervoStore {
        open?.takeIf { openWritable == canWrite }?.let { return it }
        close()
        val applied = applied()
        if (applied.any { it !in migrations }) refuse(ErrorCode.ARCHIVE_INCOMPATIBLE, NEWER)
        val upcoming = migrations.firstOrNull { it !in applied }
        if (upcoming != null) {
            if (!canWrite) refuse(ErrorCode.ARCHIVE_INCOMPATIBLE, OLDER)
            factory.keepAcervoCopy(dataDir, "before-${upcoming.removeSuffix(".sql")}")
            factory.migrateAcervo(dataDir, Iso.format(nowMs()))
        }
        return factory.openAcervo(dataDir, canWrite).also {
            open = it
            openWritable = canWrite
        }
    }

    /** The migrations a database has, read without being able to change it. */
    suspend fun applied(): List<String> = factory.openAcervo(dataDir, writable = false).use {
        it.appliedMigrations()
    }

    override fun close() {
        open?.close()
        open = null
    }
}
