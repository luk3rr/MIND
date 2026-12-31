/*
 * Filename: collections/CollectionsService.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.listing.NaturalKey
import com.luk3rr.mind.core.planning.refuse
import com.luk3rr.mind.core.store.CollectionRow
import com.luk3rr.mind.core.store.CollectionRows
import com.luk3rr.mind.core.store.CollectionsWriter

private const val NO_COLLECTION = "Essa coleção não existe mais."

/** Refuses a change to a collection that is not there. */
private fun CollectionRows.requireLive(uid: String) {
    if (collections.none { it.uid == uid && !it.deleted }) refuse(ErrorCode.VALIDATION_ERROR, NO_COLLECTION)
}

private fun CollectionsWriter.setLinks(
    rows: CollectionRows,
    workspaceUid: String,
    wanted: Set<String>,
    now: String,
    unseen: Set<String> = emptySet(),
) {
    val alive = live(rows).map { it.uid }.toSet() + unseen
    if (wanted.any { it !in alive }) refuse(ErrorCode.VALIDATION_ERROR, NO_COLLECTION)
    val current = rows.links.filter {
        it.workspaceUid == workspaceUid && !it.deleted
    }.map { it.collectionUid }.toSet()
    (wanted - current).forEach { saveLink(it, workspaceUid, true, now) }
    (current - wanted).forEach { saveLink(it, workspaceUid, false, now) }
}

private fun live(rows: CollectionRows) = rows.collections.filter {
    !it.deleted
}.sortedWith(compareBy<CollectionRow> { NaturalKey(it.name) }.thenBy { it.uid })

private fun workspacesOf(rows: CollectionRows, collectionUid: String): Set<String> =
    rows.links.filter { it.collectionUid == collectionUid && !it.deleted }.mapTo(mutableSetOf()) { it.workspaceUid }

/** The use cases of the collections; each one answers the collections as they are after it. */
@Suppress("TooManyFunctions") // one function per use case
internal class CollectionsService(
    private val session: CollectionsSession,
    private val identity: WorkspaceIdentity,
    private val ids: IdSource,
) {
    suspend fun load(): Result<CollectionsView> = when (val read = session.read()) {
        is Result.Fail -> read
        is Result.Ok -> Result.Ok(view(read.data.first, read.data.second))
    }

    suspend fun create(rawName: String): Result<CollectionsView> = changing {
        val name = CollectionName.checked(rawName, rows().collections)
        insertCollection(ids.newId(), name, it)
    }

    suspend fun rename(uid: String, rawName: String): Result<CollectionsView> = changing {
        val rows = rows()
        rows.requireLive(uid)
        renameCollection(uid, CollectionName.checked(rawName, rows.collections, except = uid))
    }

    /** Deletes a collection and takes every workspace out of it; the workspaces themselves are not touched. */
    suspend fun delete(uid: String): Result<CollectionsView> = changing { now ->
        val rows = rows()
        rows.requireLive(uid)
        rows.links.filter {
            it.collectionUid == uid && !it.deleted
        }.forEach { saveLink(uid, it.workspaceUid, false, now) }
        deleteCollection(uid, now)
    }

    /** Puts a workspace of this device in exactly the collections [collectionUids] and in no other. */
    suspend fun setMembership(workspaceId: Int, collectionUids: Set<String>): Result<CollectionsView> {
        val workspaceUid = identity.identify(workspaceId)
        return changing { now -> setLinks(rows(), workspaceUid, collectionUids, now) }
    }

    /** Makes a collection and puts the workspace in it, besides the collections it is already in. */
    suspend fun createAndAssign(workspaceId: Int, rawName: String): Result<CollectionsView> {
        val workspaceUid = identity.identify(workspaceId)
        return changing { now ->
            val rows = rows()
            val uid = ids.newId()
            insertCollection(uid, CollectionName.checked(rawName, rows.collections), now)
            val current = rows.links.filter { it.workspaceUid == workspaceUid && !it.deleted }.map { it.collectionUid }
            setLinks(rows, workspaceUid, current.toSet() + uid, now, unseen = setOf(uid))
        }
    }

    /**
     * Puts a workspace of this device in one collection, or takes it out of it, and leaves the others alone. Answers
     * whether something changed. Taking out a workspace that has no identity gives it none.
     */
    suspend fun setLink(workspaceId: Int, collectionUid: String, present: Boolean): Result<Boolean> {
        val known = if (present) identity.identify(workspaceId) else identity.existing(workspaceId)
        return session.changing { now ->
            val rows = rows()
            rows.requireLive(collectionUid)
            if (known == null) return@changing false
            val linked = rows.links.any {
                it.collectionUid == collectionUid && it.workspaceUid == known && !it.deleted
            }
            if (linked != present) saveLink(collectionUid, known, present, now)
            linked != present
        }
    }

    /** The identity across devices of a workspace of this device; `null` when it has none, which gives it none. */
    suspend fun workspaceUid(workspaceId: Int): String? = identity.existing(workspaceId)

    /** Takes a workspace out of every collection, when it is deleted; nothing is made when there are no collections. */
    suspend fun forgetWorkspace(workspaceUid: String): Result<CollectionsView> {
        val read = session.read()
        if (read is Result.Ok && read.data.first.links.none { it.workspaceUid == workspaceUid && !it.deleted }) {
            return Result.Ok(view(read.data.first, read.data.second))
        }
        return changing { now ->
            rows().links.filter { it.workspaceUid == workspaceUid && !it.deleted }
                .forEach { saveLink(it.collectionUid, workspaceUid, false, now) }
        }
    }

    /** The collections as the planning filters by them; empty when they cannot be read. */
    suspend fun refs(): List<CollectionRef> {
        val read = session.read() as? Result.Ok ?: return emptyList()
        val rows = read.data.first
        return live(rows).map { collection ->
            CollectionRef(collection.uid, collection.name, workspacesOf(rows, collection.uid))
        }
    }

    private suspend fun changing(block: CollectionsWriter.(now: String) -> Unit): Result<CollectionsView> =
        when (val done = session.changing(block)) {
            is Result.Fail -> done
            is Result.Ok -> load()
        }

    private suspend fun view(rows: CollectionRows, writable: Boolean): CollectionsView {
        val collections = live(rows)
        val wanted = collections.flatMapTo(mutableSetOf()) { workspacesOf(rows, it.uid) }
        val found = if (wanted.isEmpty()) emptyMap() else identity.linked(wanted)
        return CollectionsView(
            collections.map { collection ->
                val uids = workspacesOf(rows, collection.uid)
                val here = uids.mapNotNull(found::get).map { it.id }.sorted()
                CollectionView(collection.uid, collection.name, here, uids.size - here.size)
            },
            writable,
        )
    }
}
