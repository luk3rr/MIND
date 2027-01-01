/*
 * Filename: ReviewFacts.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.metrics

import com.luk3rr.mind.core.store.DayAnswers

/** The cards waiting and the answers given in one workspace; [due] has the oldest first. */
data class WorkspaceReviews(
    val id: Int,
    val name: String,
    val archived: Boolean,
    val due: List<String>,
    val answers: List<DayAnswers>,
)

/** Reviews across workspaces; [dayStart] and [dayEnd] are the UTC instants the current study day runs between. */
data class ReviewFacts(
    val dayStart: String,
    val dayEnd: String,
    val workspaces: List<WorkspaceReviews>,
    val unavailable: List<String>,
)
