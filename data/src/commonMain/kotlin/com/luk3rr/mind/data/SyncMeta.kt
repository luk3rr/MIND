/*
 * Filename: SyncMeta.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.luk3rr.mind.core.store.WORKSPACE_SYNC_ID_KEY
import com.luk3rr.mind.core.sync.SyncSummary
import com.luk3rr.mind.core.sync.VersionVector
import com.luk3rr.mind.core.sync.toJson
import com.luk3rr.mind.core.sync.versionVectorOf
import com.luk3rr.mind.data.workspace.WorkspaceDatabase

/** The `meta` key of the identity of the workspace across devices. */
internal const val META_SYNC_ID = WORKSPACE_SYNC_ID_KEY

/** The `meta` key of the version vector. */
internal const val META_SYNC_VECTOR = "sync.vector"

internal fun WorkspaceDatabase.syncId(): String? = metaQueries.selectOne(META_SYNC_ID).executeAsOneOrNull()

internal fun WorkspaceDatabase.syncVector(): VersionVector =
    versionVectorOf(metaQueries.selectOne(META_SYNC_VECTOR).executeAsOneOrNull())

/** Counts one change of [device]; does nothing while the workspace never turned synchronization on. */
internal fun WorkspaceDatabase.bumpSyncVector(device: String) {
    if (syncId() != null) metaQueries.upsert(META_SYNC_VECTOR, syncVector().bump(device).toJson())
}

/** Gives the workspace its identity (kept when it already has one) and counts the first change of [device]. */
internal fun WorkspaceDatabase.enableSync(syncId: String, device: String) {
    if (syncId() == null) metaQueries.upsert(META_SYNC_ID, syncId)
    metaQueries.upsert(META_SYNC_VECTOR, syncVector().bump(device).toJson())
}

/** Makes the vector the merge of this one and [remote] plus one change of [device]: this side is now strictly newer. */
internal fun WorkspaceDatabase.keepLocalSync(remote: VersionVector, device: String) {
    metaQueries.upsert(META_SYNC_VECTOR, syncVector().merge(remote).bump(device).toJson())
}

/** How much the workspace holds: cards, questions and attempts, counted straight from the tables. */
internal fun SqlDriver.summary(): SyncSummary = executeQuery(
    null,
    "SELECT (SELECT count(*) FROM live_item AS item WHERE kind = 'card'), " +
        "(SELECT count(*) FROM live_item AS item WHERE kind = 'question'), (SELECT count(*) FROM attempt)",
    { cursor ->
        cursor.next()
        QueryResult.Value(
            SyncSummary(
                checkNotNull(cursor.getLong(0)).toInt(),
                checkNotNull(cursor.getLong(1)).toInt(),
                checkNotNull(cursor.getLong(2)).toInt(),
            ),
        )
    },
    0,
).value
