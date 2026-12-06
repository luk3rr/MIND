/*
 * Filename: PlanningLog.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.collections.CollectionsSession
import com.luk3rr.mind.core.planning.PlanningSession

/** The name under which the study planning is exchanged; the ids of workspaces are random and never this one. */
const val PLANNING_SYNC_ID = "planning"

/** How the planning is called in the outcomes and in the history. */
const val PLANNING_NAME = "Planejamento"

/** The name under which the collections of workspaces are exchanged; the ids of workspaces are random. */
const val COLLECTIONS_SYNC_ID = "collections"

/** How the collections are called in the outcomes and in the history. */
const val COLLECTIONS_NAME = "Coleções"

/** A database that is not tied to a workspace and goes to every paired device. */
interface SharedLog {
    /** The format this app keeps the planning in. */
    val revision: String

    /** Whether this device has a planning. */
    suspend fun exists(): Boolean

    /**
     * Runs [block] over the log of changes of the planning, which is made first when there is none and brought up to
     * date when it is older; no other action of the planning runs meanwhile.
     */
    suspend fun <T> exchanging(block: (ChangeLog) -> T): T
}

/** The study planning, as far as synchronization needs it. */
interface PlanningLog : SharedLog

/** The collections of workspaces, as far as synchronization needs them. */
interface CollectionsLog : SharedLog

/** No collections at all, for what has none to exchange. */
internal object NoCollections : CollectionsLog {
    override val revision = ""

    override suspend fun exists() = false

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = error("there are no collections to exchange")
}

/** The planning and the collections: what goes to every paired device without being linked first. */
internal class SharedDatabases(planning: PlanningLog, collections: CollectionsLog) {
    val all: List<SharedTarget> = listOf(
        SharedTarget(PLANNING_SYNC_ID, PLANNING_NAME, planning),
        SharedTarget(COLLECTIONS_SYNC_ID, COLLECTIONS_NAME, collections),
    )

    fun find(syncId: String): SharedTarget? = all.firstOrNull { it.syncId == syncId }

    fun isShared(syncId: String) = all.any { it.syncId == syncId }
}

/** The planning of the core, one action at a time with everything else that uses it. */
internal class CorePlanningLog(private val session: PlanningSession, override val revision: String) : PlanningLog {
    override suspend fun exists() = session.exists()

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = session.exchanging(block)
}

/** The collections of the core, one action at a time with everything else that uses them. */
internal class CoreCollectionsLog(private val session: CollectionsSession, override val revision: String) :
    CollectionsLog {
    override suspend fun exists() = session.exists()

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = session.exchanging(block)
}
