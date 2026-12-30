/*
 * Filename: PlanFolds.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.planning.LaneState

private const val FOLDS = "plan-folded"
private const val SEPARATOR = ","

internal fun subjectFold(uid: String): String = "subject:$uid"

internal fun laneFold(uid: String): String = "lane:$uid"

internal fun stateFold(state: LaneState): String = "state:${state.name}"

/** What of the planning the person folded on this device; everything is open until then. */
class PlanFolds(private val memory: SessionMemory?) {
    private var folded by mutableStateOf(
        memory?.preference(FOLDS)?.split(SEPARATOR)?.toSet().orEmpty(),
    )

    fun isFolded(key: String): Boolean = key in folded

    fun toggle(key: String) = keep(if (key in folded) folded - key else folded + key)

    fun foldAll(keys: List<String>) = keep(folded + keys)

    fun openAll(keys: List<String>) = keep(folded - keys.toSet())

    private fun keep(next: Set<String>) {
        folded = next
        memory?.savePreference(FOLDS, next.joinToString(SEPARATOR).ifEmpty { null })
    }
}

/** Whether a state shows its tasks: what a search finds is always shown. */
internal fun PlanningModel.stateOpen(state: LaneState): Boolean =
    search.isNotBlank() || !folds.isFolded(stateFold(state))

/** Whether a lane of a board shows its tasks, with the same rule. */
internal fun PlanningModel.laneOpen(laneUid: String): Boolean =
    search.isNotBlank() || !folds.isFolded(laneFold(laneUid))
