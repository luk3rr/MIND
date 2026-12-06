/*
 * Filename: collections/CollectionModels.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

/** A collection as the screens show it, with the workspaces of this device that are in it. */
data class CollectionView(
    val uid: String,
    val name: String,
    /** The workspaces of this device in the collection, by number. */
    val workspaceIds: List<Int>,
    /** How many workspaces of the collection are not on this device. */
    val absent: Int,
)

/** The collections in alphabetical order, and whether this device may change them. */
data class CollectionsView(val collections: List<CollectionView> = emptyList(), val writable: Boolean = false) {
    fun collection(uid: String): CollectionView? = collections.firstOrNull { it.uid == uid }

    /** The collections a workspace of this device is in. */
    fun of(workspaceId: Int): List<CollectionView> = collections.filter { workspaceId in it.workspaceIds }

    /** The workspaces among [all] that are in no collection. */
    fun unassigned(all: List<Int>): List<Int> {
        val assigned = collections.flatMapTo(mutableSetOf()) { it.workspaceIds }
        return all.filter { it !in assigned }
    }
}

/** A collection as the planning sees it: the identities across devices of the workspaces in it. */
data class CollectionRef(val uid: String, val name: String, val workspaceUids: Set<String>)
