/*
 * Filename: planning/PlanningImportModel.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

/** How much a planning holds, as its screens would show it. */
data class PlanningCounts(val queued: Int, val concluded: Int, val tasks: Int) {
    val empty: Boolean get() = queued + concluded == 0
}

/** What a backup that was examined would bring, and what it would replace. */
data class PlanningImport(
    /** The study day the backup was written, as `yyyy-mm-dd`; `null` when it does not say. */
    val exportedDay: String?,
    val incoming: PlanningCounts,
    /** What the planning here holds; `null` when there is none, or it has no subject. */
    val current: PlanningCounts? = null,
    /** There is a planning here that cannot be read. */
    val unreadable: Boolean = false,
) {
    /** Whether importing takes something away. */
    val replaces: Boolean get() = unreadable || current != null
}

/** The planning after an import, and where the one it replaced was kept. */
data class PlanningImported(val plan: PlanView, val keptAt: String? = null)
