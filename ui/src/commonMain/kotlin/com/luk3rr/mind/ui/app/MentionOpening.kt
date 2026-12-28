/*
 * Filename: MentionOpening.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionTarget
import kotlinx.coroutines.launch

/** How the screens of the planning open what a description mentions. */
@Composable
internal fun rememberMentionOpener(screen: ShellScreen): MentionOpener {
    val scope = rememberCoroutineScope()
    val model = screen.model
    val models = screen.models
    val windows = LocalPdfWindow.current != null
    return remember(model, models, windows) {
        MentionOpener(windows) { target, page, inWindow ->
            scope.launch {
                if (inWindow) openApart(model, models, target, page) else openHere(model, target, page)
            }
        }
    }
}

private suspend fun openHere(model: AppModel, target: MentionTarget, page: Int?) {
    when (target.kind) {
        MentionKind.CARD -> {
            val planning = model.planning
            planning.plan?.subjects?.firstNotNullOfOrNull { subject ->
                subject.tasks.firstOrNull { it.uid == target.uid }
            }?.let { planning.boards.openOver(it) }
        }

        MentionKind.SUBJECT -> {
            model.planning.boards.setAside(model.planning.board)
            model.goTo(Section.PLANO)
            model.planning.openBoard(target.uid)
        }

        MentionKind.BOOK -> openMentionedBook(model, target, page)

        MentionKind.MATERIAL -> openMaterial(model, target, page)
    }
}

private fun openMentionedBook(model: AppModel, target: MentionTarget, page: Int?) {
    // A book already in a window of its own only has to come forward; the card stays where it is.
    if (model.acervo.raiseWindow(target.uid, page)) return
    val boards = model.planning.boards
    boards.setAside(model.planning.board)
    model.openBook(target.uid, target.name, page)
    if (model.pdfs.visible == null) boards.resume(model.planning.board)
}

private suspend fun openMaterial(model: AppModel, target: MentionTarget, page: Int?) {
    val id = target.materialId ?: return
    val workspace = workspaceOf(model, target) ?: return
    val boards = model.planning.boards
    boards.setAside(model.planning.board)
    if (target.paged) {
        model.selectPdf(model.pdfs.tab(PdfKey.Material(workspace.id, id), workspace.name, "PDF"), page)
    } else {
        model.pendingChunks = ChunkTarget(id)
        if (!model.isInside(workspace.id)) model.open(workspace)
        if (model.isInside(workspace.id)) model.goTo(Section.BIBLIOTECA)
    }
    // It did not open (the workspace asks to be claimed first): the card comes back at once.
    if (!model.isInside(workspace.id)) {
        model.pendingChunks = null
        boards.resume(model.planning.board)
    }
}

/** A window of its own leaves the card where it is. */
private suspend fun openApart(model: AppModel, models: ShellModels, target: MentionTarget, page: Int?) {
    if (target.kind == MentionKind.BOOK) {
        val root = model.acervo.root
        val books = (model.core?.acervo?.load(root) as? Result.Ok)?.data?.books.orEmpty()
        books.firstOrNull { it.uid == target.uid }?.let { model.acervo.openWindow(it, page) }
        return
    }
    val id = target.materialId ?: return
    val workspace = workspaceOf(model, target) ?: return
    if (workspace.id != models.workspaceId && model.core?.openWorkspace(workspace.id) !is Result.Ok) return
    models.windows.show(ReaderTarget(id), from = workspace.id, visit = page)
}

private suspend fun workspaceOf(model: AppModel, target: MentionTarget): WorkspaceInfo? =
    (model.core?.listWorkspaces() as? Result.Ok)?.data?.workspaces?.firstOrNull { it.id == target.workspaceId }
