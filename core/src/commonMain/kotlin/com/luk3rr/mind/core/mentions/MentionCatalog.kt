/*
 * Filename: mentions/MentionCatalog.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import com.luk3rr.mind.core.AcervoApi
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.PlanningApi
import com.luk3rr.mind.core.collections.WorkspaceIdentity
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WORKSPACE_SYNC_ID_KEY
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore

private const val CATALOG = "Acervo"
private const val PLAN = "Plano"

/** What could be read of one workspace; [targets] is `null` when it could not be. */
private class WorkspaceRead(val identity: String?, val targets: List<MentionTarget>?)

/** Gathers what can be mentioned from the planning, the catalog of books and every workspace of the folder. */
internal class MentionCatalog(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val stores: OpenWorkspaces,
    private val identity: WorkspaceIdentity,
    private val planning: () -> PlanningApi,
    private val acervo: () -> AcervoApi,
) : MentionsApi {
    override suspend fun index(): Result<MentionIndex> {
        val unreadable = mutableSetOf<MentionKind>()
        val targets = mutableListOf<MentionTarget>()
        when (val plan = planning().load()) {
            is Result.Ok -> targets += planTargets(plan.data)
            is Result.Fail -> unreadable += listOf(MentionKind.CARD, MentionKind.SUBJECT)
        }
        val books = acervo()
        when (val catalog = if (books.available) books.load(null) else null) {
            is Result.Ok -> targets += catalog.data.books.map {
                MentionTarget(
                    MentionKind.BOOK,
                    it.uid,
                    it.title,
                    CATALOG,
                    materialKind = it.format,
                    pages = it.pages,
                )
            }

            else -> unreadable += MentionKind.BOOK
        }
        val hidden = mutableSetOf<String>()
        var unknown = false
        for (row in factory.openApp(dataDir).use { it.workspaces() }) {
            val read = read(row)
            when {
                read.targets != null -> targets += read.targets
                read.identity != null -> hidden += read.identity
                else -> unknown = true
            }
        }
        return Result.Ok(MentionIndex(targets, unreadable, hidden, unknown))
    }

    override suspend fun link(target: MentionTarget): Result<Mention> {
        val ref = target.ref ?: try {
            MentionRef(target.kind, target.uid, identity.identify(checkNotNull(target.workspaceId)))
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            return com.luk3rr.mind.core.contract.fail(
                com.luk3rr.mind.core.contract.ErrorCode.VALIDATION_ERROR,
                "Não foi possível ligar este material: ${error.message}",
            )
        }
        return Result.Ok(Mention(ref, target.name))
    }

    private fun planTargets(plan: PlanView): List<MentionTarget> = plan.subjects.flatMap { subject ->
        val cards = subject.tasks.map { task ->
            MentionTarget(
                MentionKind.CARD,
                task.uid,
                listOfNotNull(task.id, task.title).joinToString(" "),
                subject.title,
                aliases = task.formerIds,
            )
        }
        listOf(MentionTarget(MentionKind.SUBJECT, subject.uid, subject.title, PLAN)) + cards
    }

    private suspend fun read(row: WorkspaceRow): WorkspaceRead {
        var known: String? = null
        return try {
            val open = stores[row.id]?.store
            if (open != null) {
                read(row, open)
            } else if (!factory.workspaceExists(dataDir, row.folder)) {
                WorkspaceRead(null, emptyList())
            } else {
                factory.openWorkspace(dataDir, row.folder).use { store ->
                    known = store.meta()[WORKSPACE_SYNC_ID_KEY]
                    val applied = store.appliedMigrations()
                    if (stores.migrationProblem(applied, stores.knownWorkspace) != null) {
                        WorkspaceRead(known, null)
                    } else {
                        read(row, store)
                    }
                }
            }
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            WorkspaceRead(known, null)
        }
    }

    private suspend fun read(row: WorkspaceRow, store: WorkspaceStore): WorkspaceRead {
        val identity = store.meta()[WORKSPACE_SYNC_ID_KEY]
        val targets = store.materials().mapNotNull { material ->
            val uid = store.materialUid(material.id) ?: return@mapNotNull null
            MentionTarget(
                MentionKind.MATERIAL,
                uid,
                material.title,
                row.name,
                identity,
                row.id,
                material.id,
                material.kind,
                pages = material.pageCount,
                archived = row.archivedAt != null,
            )
        }
        return WorkspaceRead(identity, targets)
    }
}
