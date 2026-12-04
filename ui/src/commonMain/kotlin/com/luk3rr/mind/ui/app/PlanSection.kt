/*
 * Filename: PlanSection.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable

/** The cycle, or the board of a subject while one is open over it. */
@Composable
internal fun PlanSection(model: PlanningModel, openWorkspace: (Int) -> Unit) {
    val subject = model.board?.let { model.plan?.subject(it) }
    if (subject != null) BoardScreen(model, subject, openWorkspace) else CicloScreen(model)
}
