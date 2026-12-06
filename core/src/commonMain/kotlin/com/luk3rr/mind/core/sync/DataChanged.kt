/*
 * Filename: DataChanged.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

/** How many item identifiers a [DataChanged] names before it only says that many things changed. */
internal const val MAX_NAMED_ITEMS = 200

/**
 * What an exchange changed in this device, for the open screens to read again. It carries no content: only which
 * database ([syncId], and [workspaceId] when it is a workspace here), which kinds of rows ([entities]) and, for the
 * cards and questions, which ones ([itemUids]; `null` when there are too many to name or the whole copy is new).
 */
data class DataChanged(
    val syncId: String,
    val workspaceId: Int?,
    val entities: Set<String>,
    val itemUids: Set<String>?,
)

/** The change an exchange that applied [applied] made to [syncId]. */
internal fun dataChangedBy(syncId: String, workspaceId: Int?, applied: List<Applied>): DataChanged {
    val items = applied.filter { it.change.entity == ITEM_ENTITY }.map { it.change.uid }.toSet()
    return DataChanged(
        syncId,
        workspaceId,
        applied.map { it.change.entity }.toSet(),
        items.takeIf { it.size <= MAX_NAMED_ITEMS },
    )
}

/** The `entity` of the cards and questions of a workspace. */
internal const val ITEM_ENTITY = "item"
