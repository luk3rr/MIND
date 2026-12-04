/*
 * Filename: ScriptedSelection.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.SelectionApi
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.FeedbackOption
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SelectionDiscarded
import com.luk3rr.mind.core.contract.SelectionDraft
import com.luk3rr.mind.core.contract.SelectionEstimate
import com.luk3rr.mind.core.contract.SelectionRequest
import com.luk3rr.mind.core.contract.SelectionResult

private const val QUOTE = "Primeira linha segunda linha"

internal fun cardSuggestion(front: String) =
    SelectionDraft(CardDraft(CardSubtype.QA, front, "Verso."), "Biologia", QUOTE)

internal fun questionSuggestion(statement: String) = SelectionDraft(
    QuestionDraft(
        QuestionSubtype.MULTIPLE_CHOICE,
        statement,
        listOf(FeedbackOption("A", "Sim", "Porque."), FeedbackOption("B", "Não", "Porque não.")),
        "B",
        "Explicado.",
    ),
    null,
    QUOTE,
)

/** Answers `selection:*` with what the test puts in [drafts], and keeps what was asked. */
class ScriptedSelection : SelectionApi {
    var drafts: List<SelectionDraft> = emptyList()
    var refusal: Result.Fail? = null
    val asked = mutableListOf<SelectionRequest>()

    override suspend fun estimate(input: SelectionRequest) = Result.Ok(SelectionEstimate(0.0123, 100))

    override suspend fun generate(input: SelectionRequest): Result<SelectionResult> {
        asked += input
        return refusal ?: Result.Ok(SelectionResult(drafts, SelectionDiscarded(1, 1, 0), 0.01))
    }
}
