/*
 * Filename: EditAssist.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.assist.applyFields
import com.luk3rr.mind.core.assist.changedFields
import com.luk3rr.mind.core.contract.AssistAction
import com.luk3rr.mind.core.contract.AssistInput
import com.luk3rr.mind.core.contract.AssistProposal
import com.luk3rr.mind.core.contract.CardDraft
import com.luk3rr.mind.core.contract.CardSubtype
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.QuestionDraft
import com.luk3rr.mind.core.contract.QuestionSubtype
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val MAX_QUOTE = 2000

/** The help of the model for the items of a workspace. */
class ItemAssist(private val core: CoreApi, private val workspaceId: Int) {
    internal suspend fun ask(action: AssistAction, item: ReviewItem, state: EditState): Result<AssistProposal>? {
        val input = try {
            AssistInput(
                workspaceId,
                action,
                draftOf(item, state),
                state.help.instruction.ifBlank { null },
                state.topic.ifBlank { null },
                item.quote.take(MAX_QUOTE).ifBlank { null },
            )
        } catch (_: IllegalArgumentException) {
            return null
        }
        return core.assist.improve(input)
    }
}

/** The help of the model in the edit dialog; `null` where there is none. */
val LocalItemAssist = staticCompositionLocalOf<ItemAssist?> { null }

/** What was asked of the model in an edit dialog, and what came back. */
internal class HelpState {
    var open by mutableStateOf(false)
    var instruction by mutableStateOf("")
    var asking by mutableStateOf(false)
    var proposal: AssistProposal? by mutableStateOf(null)
    var problem: String? by mutableStateOf(null)
}

/** The text now in the dialog, as the model reads it. */
private fun draftOf(item: ReviewItem, state: EditState): ItemDraft = if (item.kind == "question") {
    val subtype = if (item.subtype == "certo_errado") QuestionSubtype.CERTO_ERRADO else QuestionSubtype.MULTIPLE_CHOICE
    val options = if (subtype == QuestionSubtype.CERTO_ERRADO) emptyList() else state.options.toList()
    QuestionDraft(subtype, state.front, options, state.answer, state.back)
} else {
    val subtype = CardSubtype.entries.firstOrNull { it.name.equals(item.subtype, ignoreCase = true) } ?: CardSubtype.QA
    CardDraft(subtype, state.front, state.back)
}

/** Puts in the dialog the fields of the proposal named by [keys]. */
private fun take(item: ReviewItem, state: EditState, keys: Set<String>) {
    val proposal = state.help.proposal ?: return
    when (val next = applyFields(draftOf(item, state), proposal.proposal, keys)) {
        is CardDraft -> {
            state.front = next.front
            state.back = next.back
        }

        is QuestionDraft -> {
            state.front = next.statement
            state.back = next.explanation
            state.answer = next.answer
            if (next.options.isNotEmpty()) {
                state.options.clear()
                state.options.addAll(next.options)
            }
        }
    }
    if (changedFields(draftOf(item, state), proposal.proposal).isEmpty()) state.help.proposal = null
}

/** "Ajuda do modelo" for an item being edited: nothing in it changes until the person takes the proposal. */
@Composable
internal fun EditAssist(item: ReviewItem, state: EditState) {
    val assist = LocalItemAssist.current ?: return
    val help = state.help
    TextButton({ help.open = !help.open }, Modifier.heightIn(min = TOUCH_TARGET).testTag("edit-assist")) {
        Text("Ajuda do modelo")
    }
    if (!help.open) return
    AssistButtons(assist, item, state)
    OutlinedTextField(
        help.instruction,
        { help.instruction = it },
        Modifier.fillMaxWidth().testTag("edit-instruction"),
        label = { Text("O que ajustar (só para \"Ajustar\")") },
        singleLine = true,
    )
    if (help.asking) Text("Pedindo ao modelo…")
    help.problem?.let { Text(it, Modifier.testTag("edit-assist-problem")) }
    help.proposal?.let { answer ->
        val fields = runCatching { changedFields(draftOf(item, state), answer.proposal) }.getOrDefault(emptyList())
        ProposalView(
            fields,
            answer.costUsd,
            "edit",
            onAccept = { take(item, state, setOf(it)) },
            onAcceptAll = {
                take(item, state, fields.map { it.key }.toSet())
                help.proposal = null
            },
            onDiscard = { help.proposal = null },
        )
    }
}

@Composable
private fun AssistButtons(assist: ItemAssist, item: ReviewItem, state: EditState) {
    val scope = rememberCoroutineScope()
    val help = state.help
    val actions = remember {
        listOf(AssistAction.IMPROVE to "Melhorar", AssistAction.FIX to "Corrigir", AssistAction.ADJUST to "Ajustar")
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEach { (action, label) ->
            OutlinedButton(
                {
                    scope.launch {
                        help.asking = true
                        help.proposal = null
                        help.problem = null
                        try {
                            when (val result = assist.ask(action, item, state)) {
                                null -> help.problem = "Algum campo passou do tamanho máximo."

                                is Result.Ok -> help.proposal = result.data

                                is Result.Fail ->
                                    help.problem =
                                        result.error.fields?.joinToString(" ") { it.message } ?: result.error.message
                            }
                        } finally {
                            help.asking = false
                        }
                    }
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("edit-assist-${action.name.lowercase()}"),
                enabled = !help.asking,
            ) { Text(label) }
        }
    }
}
