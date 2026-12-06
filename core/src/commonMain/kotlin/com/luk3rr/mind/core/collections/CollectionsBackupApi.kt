/*
 * Filename: collections/CollectionsBackupApi.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.collectionsUnavailable
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.Result

/** What a backup of the collections holds, or what the collections hold now. */
data class CollectionsCounts(val collections: Int, val links: Int, val absent: Int) {
    val empty: Boolean get() = collections == 0 && links == 0
}

/** What importing a backup would bring and replace; nothing has changed yet. */
data class CollectionsImport(
    /** The day the backup was written, `yyyy-mm-dd`; `null` when it does not say. */
    val exportedDay: String?,
    val incoming: CollectionsCounts,
    /** What there is here now, which the import would replace; `null` when there is nothing. */
    val current: CollectionsCounts? = null,
    /** Whether what is here cannot be read (it is kept as it is before it is replaced). */
    val unreadable: Boolean = false,
)

/** The collections after an import, and where the ones it replaced were kept. */
data class CollectionsImported(val view: CollectionsView, val keptAt: String?)

/** The backup of the collections, a file of its own apart from those of the workspaces and the planning. */
interface CollectionsBackupApi {
    /** The name offered for the file of the backup, such as `mind-colecoes-2026-11-14.zip`. */
    suspend fun backupFileName(): Result<String> = collectionsUnavailable()

    /** Writes the backup of the collections to [sink]. */
    suspend fun exportBackup(sink: ByteSink): Result<EmptyOutput> = collectionsUnavailable()

    /** Examines the backup in [source] and says what it would bring and replace; nothing changes yet. */
    suspend fun prepareImport(source: ByteSource): Result<CollectionsImport> = collectionsUnavailable()

    /** Puts the examined backup in the place of the collections, keeping a copy of the ones there were. */
    suspend fun confirmImport(): Result<CollectionsImported> = collectionsUnavailable()

    /** Gives up the examined backup. */
    suspend fun cancelImport(): Result<EmptyOutput> = collectionsUnavailable()
}

internal class CollectionsBackupApiImpl(
    private val backup: CollectionsBackup,
    private val importer: CollectionsImporter,
) : CollectionsBackupApi {
    override suspend fun backupFileName() = backup.fileName()

    override suspend fun exportBackup(sink: ByteSink) = backup.export(sink)

    override suspend fun prepareImport(source: ByteSource) = importer.prepare(source)

    override suspend fun confirmImport() = importer.confirm()

    override suspend fun cancelImport() = importer.cancel()
}
