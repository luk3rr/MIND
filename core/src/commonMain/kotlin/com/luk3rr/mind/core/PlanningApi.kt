/*
 * Filename: PlanningApi.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.planning.AdvanceUndo
import com.luk3rr.mind.core.planning.Advanced
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.PlanningService

private const val UNAVAILABLE = "O planejamento não está disponível aqui."

private fun unavailable() = fail(ErrorCode.OPEN_FAILED, UNAVAILABLE)

/** The study planning, above the workspaces: a queue of subjects. Every change answers the planning after it. */
interface PlanningApi {
    suspend fun load(): Result<PlanView> = unavailable()

    /** Adds a subject at the end of the queue. */
    suspend fun createSubject(title: String): Result<PlanView> = unavailable()

    /** Moves the queue on: the current subject counts as seen now and the next one becomes the current. */
    suspend fun advance(): Result<Advanced> = unavailable()

    suspend fun undoAdvance(undo: AdvanceUndo): Result<PlanView> = unavailable()

    /** Makes a subject the current one without counting the one left as seen. */
    suspend fun makeCurrent(subjectUid: String): Result<PlanView> = unavailable()
}

/** For cores without a planning. */
internal object NoPlanning : PlanningApi

internal class PlanningApiImpl(private val service: PlanningService) : PlanningApi {
    override suspend fun load() = service.load()

    override suspend fun createSubject(title: String) = service.createSubject(title)

    override suspend fun advance() = service.advance()

    override suspend fun undoAdvance(undo: AdvanceUndo) = service.undoAdvance(undo)

    override suspend fun makeCurrent(subjectUid: String) = service.makeCurrent(subjectUid)
}
