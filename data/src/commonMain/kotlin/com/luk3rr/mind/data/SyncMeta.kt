/*
 * Filename: SyncMeta.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.store.WORKSPACE_SYNC_ID_KEY
import com.luk3rr.mind.data.workspace.WorkspaceDatabase

/** The `meta` key of the identity of the workspace across devices. */
internal const val META_SYNC_ID = WORKSPACE_SYNC_ID_KEY

internal fun WorkspaceDatabase.syncId(): String? = metaQueries.selectOne(META_SYNC_ID).executeAsOneOrNull()

/** Gives the workspace its identity; one it already has stays. */
internal fun WorkspaceDatabase.enableSync(syncId: String) {
    if (syncId() == null) metaQueries.upsert(META_SYNC_ID, syncId)
}
