/*
 * Filename: CollectionsApi.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.collections.CollectionsBackupApi
import com.luk3rr.mind.core.collections.CollectionsService
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.collections.WorkspaceIdentity
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceDeleteInput
import com.luk3rr.mind.core.contract.fail

private const val UNAVAILABLE = "As coleções não estão disponíveis aqui."

internal fun collectionsUnavailable() = fail(ErrorCode.OPEN_FAILED, UNAVAILABLE)

/**
 * The collections: named groups of workspaces, above the workspaces. A workspace may be in several or in none. Every
 * change answers the collections anew.
 */
interface CollectionsApi : CollectionsBackupApi {
    suspend fun load(): Result<CollectionsView> = collectionsUnavailable()

    suspend fun create(name: String): Result<CollectionsView> = collectionsUnavailable()

    suspend fun rename(collectionUid: String, name: String): Result<CollectionsView> = collectionsUnavailable()

    /** Deletes a collection; the workspaces in it stay as they are. */
    suspend fun delete(collectionUid: String): Result<CollectionsView> = collectionsUnavailable()

    /** Puts a workspace in exactly the collections given and in no other. */
    suspend fun setMembership(workspaceId: Int, collectionUids: Set<String>): Result<CollectionsView> =
        collectionsUnavailable()

    /** Makes a collection and puts the workspace in it, besides the collections it is already in. */
    suspend fun createAndAssign(workspaceId: Int, name: String): Result<CollectionsView> = collectionsUnavailable()

    /** Puts a workspace in one collection or takes it out, leaving the others; answers whether something changed. */
    suspend fun setLink(workspaceId: Int, collectionUid: String, present: Boolean): Result<Boolean> =
        collectionsUnavailable()

    /** The identity across devices of a workspace; `null` when it has none, which gives it none. */
    suspend fun workspaceUid(workspaceId: Int): String? = null
}

/** For cores without collections. */
internal object NoCollections : CollectionsApi

internal class CollectionsApiImpl(private val service: CollectionsService, backup: CollectionsBackupApi) :
    CollectionsApi,
    CollectionsBackupApi by backup {
    override suspend fun load() = service.load()

    override suspend fun create(name: String) = service.create(name)

    override suspend fun rename(collectionUid: String, name: String) = service.rename(collectionUid, name)

    override suspend fun delete(collectionUid: String) = service.delete(collectionUid)

    override suspend fun setMembership(workspaceId: Int, collectionUids: Set<String>) =
        service.setMembership(workspaceId, collectionUids)

    override suspend fun createAndAssign(workspaceId: Int, name: String) = service.createAndAssign(workspaceId, name)

    override suspend fun setLink(workspaceId: Int, collectionUid: String, present: Boolean) =
        service.setLink(workspaceId, collectionUid, present)

    override suspend fun workspaceUid(workspaceId: Int) = service.workspaceUid(workspaceId)
}

/** Workspaces that, once one is deleted, also leave the collections it was in. */
internal class WorkspacesLeavingCollections(
    private val workspaces: WorkspacesApi,
    private val identity: WorkspaceIdentity,
    private val collections: CollectionsService,
) : WorkspacesApi by workspaces {
    override suspend fun delete(input: WorkspaceDeleteInput): Result<EmptyOutput> {
        val identityOf = identity.existing(input.id)
        val deleted = workspaces.delete(input)
        // A workspace that is gone but still counted in a collection only shows as one that is not on this device.
        if (deleted is Result.Ok && identityOf != null) collections.forgetWorkspace(identityOf)
        return deleted
    }
}
