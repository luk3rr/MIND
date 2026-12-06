/*
 * Filename: collections/CollectionsImporter.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.backup.WorkspaceArchives
import com.luk3rr.mind.core.clock.Clock
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.planning.refuse
import com.luk3rr.mind.core.store.CollectionRows
import com.luk3rr.mind.core.store.KnownMigrations

private const val NOT_ZIP = "O arquivo não é um .zip válido."
private const val NO_FILES = "Este aparelho não lê backups."
private const val NOTHING_PENDING = "Escolha o arquivo do backup de novo."
private const val CANNOT_IMPORT = "Não foi possível importar as coleções"
private const val BEFORE_IMPORT = "before-import"
private const val UNREADABLE = "unreadable"
private const val DATE_CHARS = 10

/** How many of the copies taken before an import are kept. */
internal const val COLLECTIONS_IMPORT_COPIES = 5

/** What importing needs of the device. */
internal class CollectionsSurroundings(
    /** What reads the zip of a backup; `null` where the device cannot. */
    val archives: WorkspaceArchives?,
    val known: KnownMigrations,
    val nowMs: Clock,
)

/**
 * Brings a backup in, in two steps: the file is examined aside, and only once the person confirms does it take the
 * place of the collections, after a copy of those is kept.
 */
internal class CollectionsImporter(
    private val session: CollectionsSession,
    private val archiver: CollectionsArchiver,
    private val identity: WorkspaceIdentity,
    private val service: CollectionsService,
    private val device: CollectionsSurroundings,
) {
    private var examined = false

    suspend fun prepare(source: ByteSource): Result<CollectionsImport> = session.replacing(CANNOT_IMPORT) { database ->
        examined = false
        val files = archiver.copies
        val archives = device.archives
        if (files == null || archives == null) return@replacing fail(ErrorCode.OPEN_FAILED, NO_FILES)
        val staged = archives.stage(source) ?: return@replacing fail(ErrorCode.ARCHIVE_INVALID, NOT_ZIP)
        try {
            val exportedAt = staged.use {
                val at = it.requireCollectionsBackup(device.known)
                if (!files.receive(it, MAX_COLLECTIONS_BYTES)) refuse(ErrorCode.ARCHIVE_INVALID, COLLECTIONS_TOO_BIG)
                at
            }
            val incoming = files.examine()
            val found = present(database)
            examined = true
            Result.Ok(found.copy(exportedDay = exportedAt?.let(::dayOf), incoming = incoming))
        } finally {
            if (!examined) files.discard()
        }
    }

    /** Converts and reads the received database, refusing one that is not whole. */
    private suspend fun CollectionsCopies.examine(): CollectionsCounts {
        if (!isReceivedSound()) refuse(ErrorCode.ARCHIVE_INVALID, COLLECTIONS_DAMAGED)
        val applied = readable { openReceived().use { it.appliedMigrations() } }
        if (applied.isEmpty() || applied.any { it !in device.known.collections }) {
            refuse(ErrorCode.ARCHIVE_INVALID, COLLECTIONS_DAMAGED)
        }
        adoptReadable()
        return readable { counts(openReceived().use { it.rows() }) }
    }

    private suspend fun CollectionsCopies.adoptReadable() = readable { adopt(Iso.format(device.nowMs())) }

    private suspend fun <T> readable(block: suspend () -> T): T = try {
        block()
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
        refuse(ErrorCode.ARCHIVE_INVALID, COLLECTIONS_DAMAGED)
    }

    /** What there is here now, which the import would replace. */
    private suspend fun present(database: CollectionsDatabase): CollectionsImport {
        val none = CollectionsImport(exportedDay = null, incoming = CollectionsCounts(0, 0, 0))
        if (!database.exists()) return none
        return try {
            none.copy(current = counts(database.store(canWrite = true).rows()).takeUnless { it.empty })
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            database.close()
            none.copy(unreadable = true)
        }
    }

    private suspend fun counts(rows: CollectionRows): CollectionsCounts {
        val alive = rows.collections.filter { !it.deleted }.mapTo(mutableSetOf()) { it.uid }
        val links = rows.links.filter { !it.deleted && it.collectionUid in alive }
        val found = identity.linked(links.mapTo(mutableSetOf()) { it.workspaceUid })
        return CollectionsCounts(alive.size, links.size, links.count { it.workspaceUid !in found })
    }

    private fun dayOf(instant: String): String? = runCatching { Iso.parse(instant) }.getOrNull()?.let {
        instant.take(DATE_CHARS)
    }

    /** Puts the examined backup in place and answers where the collections it replaced were kept. */
    suspend fun confirm(): Result<CollectionsImported> {
        var keptAt: String? = null
        val replaced = session.replacing(CANNOT_IMPORT) { database ->
            val files = archiver.copies
            if (files == null || !examined) return@replacing fail(ErrorCode.VALIDATION_ERROR, NOTHING_PENDING)
            var sound = false
            if (database.exists()) {
                database.close()
                sound = files.isSound()
                keptAt = if (sound) keepWhole(files, database) else files.keepAsItIs(archiver.copyName(UNREADABLE))
                database.close()
            }
            files.install(sound)
            examined = false
            if (sound) runCatching { files.prune("-$BEFORE_IMPORT.zip", COLLECTIONS_IMPORT_COPIES) }
            Result.Ok(Unit)
        }
        if (replaced is Result.Fail) return replaced
        return when (val loaded = service.load()) {
            is Result.Fail -> loaded
            is Result.Ok -> Result.Ok(CollectionsImported(loaded.data, keptAt))
        }
    }

    /** A copy of a database that is whole, in the format of the backups; even one this version cannot read. */
    private suspend fun keepWhole(files: CollectionsCopies, database: CollectionsDatabase): String {
        val revision = runCatching { database.applied().lastOrNull() }.getOrNull().orEmpty()
        return files.keep(archiver.copyName(BEFORE_IMPORT), archiver.manifest(revision))
    }

    /** Gives up an examined backup. */
    suspend fun cancel(): Result<EmptyOutput> = session.alone(CANNOT_IMPORT) {
        examined = false
        archiver.copies?.discard()
        Result.Ok(EmptyOutput())
    }
}
