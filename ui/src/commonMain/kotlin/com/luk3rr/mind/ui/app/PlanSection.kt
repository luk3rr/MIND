/*
 * Filename: PlanSection.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.luk3rr.mind.core.clock.TzOffset

/** The dialogs of the planning, which open over any of its screens. */
@Composable
internal fun PlanDialogs(model: PlanningModel, tzOffset: TzOffset) {
    // A card set aside to see something mentioned comes back here.
    LaunchedEffect(model, model.board) { model.boards.resume(model.board) }
    if (model.organizing) QueueDialog(model)
    model.backup.offer?.let { ImportPlanDialog(model, it) }
    model.deleting?.let { DeleteSubjectDialog(model, it) }
    val markers = model.boards.markers
    // The markers are organized from a task, which waits behind.
    if (markers != null) MarkerDialog(model, markers) else model.boards.editor?.let { TaskDialog(model, it) }
    model.boards.lanes?.let { LaneDialog(model, it) }
    model.boards.prefix?.let { PrefixDialog(model, it) }
    model.boards.history?.let { CardHistoryDialog(model, it, tzOffset) }
}

/** The cycle, or the board of a subject while one is open over it. */
@Composable
internal fun PlanSection(model: PlanningModel, openWorkspace: (Int) -> Unit) {
    val subject = model.board?.let { model.plan?.subject(it) }
    if (subject != null) BoardScreen(model, subject, openWorkspace) else CicloScreen(model)
}
