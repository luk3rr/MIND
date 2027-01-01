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
import com.luk3rr.mind.core.planning.BoardService
import com.luk3rr.mind.core.planning.CardHistory
import com.luk3rr.mind.core.planning.DetailService
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.PlanningService
import com.luk3rr.mind.core.planning.Restored

private const val UNAVAILABLE = "O planejamento não está disponível aqui."

internal fun unavailable() = fail(ErrorCode.OPEN_FAILED, UNAVAILABLE)

/** The study planning, above the workspaces: a queue of subjects and their boards. Every change answers it anew. */
@Suppress("TooManyFunctions") // one function per thing the person can do with the planning
interface PlanningApi :
    BoardApi,
    DetailApi,
    PlanningBackupApi {
    suspend fun load(): Result<PlanView> = unavailable()

    /** Adds a subject at the end of the queue. */
    suspend fun createSubject(title: String): Result<PlanView> = unavailable()

    /** Moves the queue on: the current subject counts as seen now and the next one becomes the current. */
    suspend fun advance(): Result<Advanced> = unavailable()

    suspend fun undoAdvance(undo: AdvanceUndo): Result<PlanView> = unavailable()

    /** Makes a subject the current one without counting the one left as seen. */
    suspend fun makeCurrent(subjectUid: String): Result<PlanView> = unavailable()

    suspend fun renameSubject(subjectUid: String, title: String): Result<PlanView> = unavailable()

    /** Sets the prefix of the identifiers of the cards of a subject; a blank one takes them away. */
    suspend fun setPrefix(subjectUid: String, prefix: String): Result<PlanView> = unavailable()

    /** Moves a subject one place up or down the queue. */
    suspend fun moveSubject(subjectUid: String, up: Boolean): Result<PlanView> = unavailable()

    /** Gives the subjects listed, of the queue, the order given, in the places they held. */
    suspend fun reorderSubjects(subjectUids: List<String>): Result<PlanView> = unavailable()

    /** Takes a subject out of the queue, keeping what it has. */
    suspend fun completeSubject(subjectUid: String): Result<PlanView> = unavailable()

    /** Puts a concluded subject back in the queue. */
    suspend fun returnSubject(subjectUid: String): Result<PlanView> = unavailable()

    /** Deletes a subject with its lanes and tasks. */
    suspend fun deleteSubject(subjectUid: String): Result<PlanView> = unavailable()

    /** Brings a deleted subject back as a new one at the end of the queue, with its lanes and tasks (a copy). */
    suspend fun restoreSubject(subjectUid: String): Result<Restored> = unavailable()

    /** Links a subject to a workspace of this device; `null` removes the link. */
    suspend fun linkWorkspace(subjectUid: String, workspaceId: Int?): Result<PlanView> = unavailable()

    /**
     * The history of every card, archived ones included. [from] and [to] (a day `yyyy-mm-dd` of this device, both
     * included, or an ISO instant) keep only the time spent between them.
     */
    suspend fun cardHistories(from: String? = null, to: String? = null): Result<List<CardHistory>> = unavailable()

    /** The instants, in epoch milliseconds, that [cardHistories] reads [from] and [to] as. */
    suspend fun period(from: String?, to: String?): Result<Pair<Long?, Long?>> = unavailable()

    /** Folds the queue over the screens into one line, or opens it, and remembers it on this device. */
    suspend fun foldBand(collapsed: Boolean): Result<PlanView> = unavailable()
}

/** For cores without a planning. */
internal object NoPlanning : PlanningApi

@Suppress("TooManyFunctions") // one line per function of the port
internal class PlanningApiImpl(
    private val service: PlanningService,
    board: BoardService,
    details: DetailService,
    backup: PlanningBackupApi,
) : PlanningApi,
    BoardApi by board,
    DetailApi by details,
    PlanningBackupApi by backup {
    override suspend fun load() = service.load()

    override suspend fun createSubject(title: String) = service.createSubject(title)

    override suspend fun advance() = service.advance()

    override suspend fun undoAdvance(undo: AdvanceUndo) = service.undoAdvance(undo)

    override suspend fun makeCurrent(subjectUid: String) = service.makeCurrent(subjectUid)

    override suspend fun renameSubject(subjectUid: String, title: String) = service.renameSubject(subjectUid, title)

    override suspend fun setPrefix(subjectUid: String, prefix: String) = service.setPrefix(subjectUid, prefix)

    override suspend fun moveSubject(subjectUid: String, up: Boolean) = service.moveSubject(subjectUid, up)

    override suspend fun reorderSubjects(subjectUids: List<String>) = service.reorderSubjects(subjectUids)

    override suspend fun completeSubject(subjectUid: String) = service.completeSubject(subjectUid)

    override suspend fun returnSubject(subjectUid: String) = service.returnSubject(subjectUid)

    override suspend fun deleteSubject(subjectUid: String) = service.deleteSubject(subjectUid)

    override suspend fun restoreSubject(subjectUid: String) = service.restoreSubject(subjectUid)

    override suspend fun linkWorkspace(subjectUid: String, workspaceId: Int?) =
        service.linkWorkspace(subjectUid, workspaceId)

    override suspend fun foldBand(collapsed: Boolean) = service.foldBand(collapsed)

    override suspend fun cardHistories(from: String?, to: String?) = service.cardHistories(from, to)

    override suspend fun period(from: String?, to: String?) = service.period(from, to)
}
