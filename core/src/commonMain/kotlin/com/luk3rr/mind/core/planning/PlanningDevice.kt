/*
 * Filename: planning/PlanningDevice.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.collections.WorkspaceIdentity
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WORKSPACE_SYNC_ID_KEY
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.workspaces.WorkspaceRegistry

private const val BAND_COLLAPSED_KEY = "planning.band_collapsed"
private const val NO_WORKSPACE = "Esse workspace não existe mais."

/**
 * What the planning keeps or looks up on this device only: the workspaces its subjects lead to, found by their identity
 * across devices, and how the band is shown (a setting of `app.db`, which never travels).
 */
internal class PlanningDevice(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val stores: OpenWorkspaces,
    private val registry: WorkspaceRegistry,
    private val ids: IdSource,
) : WorkspaceIdentity {
    private suspend fun rows(): List<WorkspaceRow> = factory.openApp(dataDir).use { it.workspaces() }

    /** The workspaces of this device among those with the identifiers [wanted]; one that cannot be read is left out. */
    override suspend fun linked(wanted: Set<String>): Map<String, LinkedWorkspace> {
        if (wanted.isEmpty()) return emptyMap()
        val found = mutableMapOf<String, LinkedWorkspace>()
        for (row in rows()) {
            val uid = identityOf(row) ?: continue
            if (uid in wanted) found.getOrPut(uid) { LinkedWorkspace(row.id, row.name) }
        }
        return found
    }

    /**
     * The identity across devices of a workspace, given to it now when it has none. It is the one synchronization uses,
     * and giving it does not turn synchronization on.
     */
    override suspend fun identify(workspaceId: Int): String {
        val row = rows().firstOrNull { it.id == workspaceId } ?: refuse(ErrorCode.WORKSPACE_NOT_FOUND, NO_WORKSPACE)
        return identityOf(row) ?: stores.swapping(workspaceId) {
            factory.openWritableWorkspace(dataDir, row.folder).use { workspace ->
                val uid = ids.newId()
                workspace.write { saveMeta(WORKSPACE_SYNC_ID_KEY, uid) }
                uid
            }
        }
    }

    override suspend fun existing(workspaceId: Int): String? = rows().firstOrNull {
        it.id == workspaceId
    }?.let { identityOf(it) }

    /**
     * Gives a workspace a new identity across devices when another workspace of this device already has its identity
     * (a backup imported next to its original), so synchronization sees two workspaces, not one.
     */
    suspend fun renewIfShared(workspaceId: Int) {
        val all = rows()
        val row = all.firstOrNull { it.id == workspaceId } ?: return
        val uid = identityOf(row) ?: return
        if (all.none { it.id != workspaceId && identityOf(it) == uid }) return
        stores.swapping(workspaceId) {
            factory.openWritableWorkspace(dataDir, row.folder).use { workspace ->
                workspace.write { saveMeta(WORKSPACE_SYNC_ID_KEY, ids.newId()) }
            }
        }
    }

    private suspend fun identityOf(row: WorkspaceRow): String? {
        if (!factory.workspaceExists(dataDir, row.folder)) return null
        return try {
            factory.openWorkspace(dataDir, row.folder).use { it.meta()[WORKSPACE_SYNC_ID_KEY] }
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            null
        }
    }

    suspend fun bandCollapsed(): Boolean =
        factory.openApp(dataDir).use { it.settingValues()[BAND_COLLAPSED_KEY] } == "1"

    suspend fun saveBandCollapsed(collapsed: Boolean): Result<Unit> = registry.changing { app ->
        app.write { saveSetting(BAND_COLLAPSED_KEY, if (collapsed) "1" else "0") }
        Result.Ok(Unit)
    }
}
