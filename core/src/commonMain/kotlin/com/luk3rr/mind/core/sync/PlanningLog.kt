/*
 * Filename: PlanningLog.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.planning.PlanningSession

/** The name under which the study planning is exchanged; the ids of workspaces are random and never this one. */
const val PLANNING_SYNC_ID = "planning"

/** How the planning is called in the outcomes and in the history. */
const val PLANNING_NAME = "Planejamento"

/** The study planning, as far as synchronization needs it. It goes to every paired device. */
interface PlanningLog {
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

/** The planning of the core, one action at a time with everything else that uses it. */
internal class CorePlanningLog(private val session: PlanningSession, override val revision: String) : PlanningLog {
    override suspend fun exists() = session.exists()

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = session.exchanging(block)
}
