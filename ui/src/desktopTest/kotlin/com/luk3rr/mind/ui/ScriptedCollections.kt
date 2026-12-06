/*
 * Filename: ScriptedCollections.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.CollectionsApi
import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

/** A collection of the scripted core: its name and the numbers of the workspaces in it. */
class ScriptedCollection(val uid: String, var name: String, val workspaceIds: MutableSet<Int> = mutableSetOf())

/** The collections kept in memory; [writable] false is a folder the app only reads. */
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
}
