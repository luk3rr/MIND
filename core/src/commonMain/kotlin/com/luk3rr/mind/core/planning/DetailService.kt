/*
 * Filename: planning/DetailService.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.planning

import com.luk3rr.mind.core.DetailApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.PlanningWriter

private const val NO_MARKER = "Esta categoria não existe mais."

/** The use cases of the categories of tasks, which the code calls markers. */
internal class DetailService(private val session: PlanningSession, private val ids: IdSource) : DetailApi {
    override suspend fun addMarker(title: String): Result<PlanView> = session.titled(title, "à categoria") { name ->
        session.changing { now ->
            insertMarker(MarkerRow(ids.newId(), name, BoardRules.lastMarkerRank(rows())), now)
        }
    }

    override suspend fun renameMarker(markerUid: String, title: String): Result<PlanView> =
        session.titled(title, "à categoria") { name ->
            session.changing {
                requireMarker(markerUid)
                renameMarker(markerUid, name)
            }
        }

    override suspend fun moveMarker(markerUid: String, up: Boolean): Result<PlanView> = session.changing {
        requireMarker(markerUid)
        val ordered = BoardRules.markers(rows()).map { it.uid to it.rank }
        Ranks.moved(ordered, markerUid, up).forEach { (uid, rank) -> saveMarkerRank(uid, rank) }
    }

    override suspend fun deleteMarker(markerUid: String): Result<PlanView> = session.changing { now ->
        requireMarker(markerUid)
        deleteMarker(markerUid, now)
    }

    private fun PlanningWriter.requireMarker(markerUid: String) {
        if (BoardRules.markers(rows()).none { it.uid == markerUid }) refuse(ErrorCode.VALIDATION_ERROR, NO_MARKER)
    }
}
