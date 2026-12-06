/*
 * Filename: ScriptedCollections.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.CollectionsApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.collections.CollectionsCounts
import com.luk3rr.mind.core.collections.CollectionsImport
import com.luk3rr.mind.core.collections.CollectionsImported
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

/** A collection of the scripted core: its name and the numbers of the workspaces in it. */
class ScriptedCollection(val uid: String, var name: String, val workspaceIds: MutableSet<Int> = mutableSetOf())

/** The collections kept in memory; [writable] false is a folder the app only reads. */
@Suppress("TooManyFunctions") // one function per function of the port
class ScriptedCollections(
    val rows: MutableList<ScriptedCollection> = mutableListOf(),
    var writable: Boolean = true,
    var absent: Int = 0,
) : CollectionsApi {
    private var next = 1

    private fun view() = Result.Ok(
        CollectionsView(
            rows.sortedBy { it.name.lowercase() }
                .map { CollectionView(it.uid, it.name, it.workspaceIds.sorted(), absent) },
            writable,
        ),
    )

    private fun taken(name: String, except: String? = null) =
        rows.any { it.uid != except && it.name.trim().lowercase() == name.trim().lowercase() }

    private fun refused(name: String, except: String? = null): Result.Fail? = when {
        !writable -> fail(ErrorCode.VALIDATION_ERROR, "A gravação ainda não foi liberada nesta pasta.")
        name.isBlank() -> fail(ErrorCode.VALIDATION_ERROR, "Dê um nome à coleção.")
        taken(name, except) -> fail(ErrorCode.VALIDATION_ERROR, "Já existe uma coleção com esse nome.")
        else -> null
    }

    override suspend fun load() = view()

    override suspend fun create(name: String): Result<CollectionsView> =
        refused(name) ?: view().also { rows += ScriptedCollection("c${next++}", name.trim()) }.let { view() }

    override suspend fun rename(collectionUid: String, name: String): Result<CollectionsView> =
        refused(name, collectionUid) ?: view().also { rows.first { it.uid == collectionUid }.name = name.trim() }
            .let { view() }

    override suspend fun delete(collectionUid: String): Result<CollectionsView> {
        if (!writable) return refused("x") ?: view()
        rows.removeAll { it.uid == collectionUid }
        return view()
    }

    override suspend fun setMembership(workspaceId: Int, collectionUids: Set<String>): Result<CollectionsView> {
        if (!writable) return refused("x") ?: view()
        rows.forEach {
            if (it.uid in collectionUids) it.workspaceIds += workspaceId else it.workspaceIds -= workspaceId
        }
        return view()
    }

    override suspend fun createAndAssign(workspaceId: Int, name: String): Result<CollectionsView> =
        refused(name) ?: run {
            rows += ScriptedCollection("c${next++}", name.trim(), mutableSetOf(workspaceId))
            view()
        }

    /** Why a backup is refused; `null` for backups that work. */
    var refuseBackup: String? = null

    /** What a backup being examined holds. */
    var offered = CollectionsImport("2026-12-01", CollectionsCounts(2, 3, 0), CollectionsCounts(1, 1, 0))

    /** What the backup went through, in order. */
    val imports = mutableListOf<String>()

    override suspend fun backupFileName(): Result<String> = Result.Ok("mind-colecoes-2026-12-06.zip")

    override suspend fun exportBackup(sink: ByteSink): Result<EmptyOutput> {
        refuseBackup?.let { return fail(ErrorCode.OPEN_FAILED, it) }
        sink.write("zip".encodeToByteArray(), 3)
        imports += "export"
        return Result.Ok(EmptyOutput())
    }

    override suspend fun prepareImport(source: ByteSource): Result<CollectionsImport> {
        refuseBackup?.let { return fail(ErrorCode.ARCHIVE_INVALID, it) }
        imports += "prepare"
        return Result.Ok(offered)
    }

    override suspend fun confirmImport(): Result<CollectionsImported> {
        imports += "confirm"
        rows.clear()
        rows += ScriptedCollection("c9", "Importada", mutableSetOf(1))
        return Result.Ok(CollectionsImported(view().data, "collections-backups/antes.zip"))
    }

    override suspend fun cancelImport(): Result<EmptyOutput> {
        imports += "cancel"
        return Result.Ok(EmptyOutput())
    }
}
