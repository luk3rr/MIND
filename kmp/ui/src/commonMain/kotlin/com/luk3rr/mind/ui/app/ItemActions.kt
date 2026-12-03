/*
 * Filename: ItemActions.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

private const val DISCARD_BODY =
    "Ele sai do estudo e da prática. O histórico de respostas é mantido e você pode restaurá-lo na aba " +
        "Descartados da revisão."

/** Fixing the item on the screen while studying or practicing: editing its text, or discarding it. */
class ItemFix(private val core: CoreApi, private val workspaceId: Int) {
    /** The item whose edit dialog is open. */
    var editing: ReviewItem? by mutableStateOf(null)
        private set
    var problem: String? by mutableStateOf(null)
        private set

    suspend fun open(itemId: Int) {
        when (val result = core.review.get(ReviewItemInput(workspaceId, itemId))) {
            is Result.Ok -> {
                problem = null
                editing = result.data.item
            }

            is Result.Fail -> problem = result.error.message
        }
    }

    fun close() {
        editing = null
    }

    /** Saves the edit; the message says why it was refused, `null` when it was saved. */
    suspend fun save(changes: ItemChanges): String? = editing?.let { saveItem(core.review, workspaceId, it, changes) }

    /** The item as it is saved now. */
    suspend fun saved(itemId: Int): ReviewItem? =
        (core.review.get(ReviewItemInput(workspaceId, itemId)) as? Result.Ok)?.data?.item

    suspend fun discard(itemId: Int): Boolean =
        when (val result = core.review.discardApproved(ReviewItemInput(workspaceId, itemId))) {
            is Result.Ok -> true.also { problem = null }
            is Result.Fail -> false.also { problem = result.error.message }
        }
}

/** "Editar" and "Descartar" for the item with [itemId], so a mistake found while studying is fixed on the spot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemActions(
    fix: ItemFix,
    itemId: Int,
    onEdited: suspend (ReviewItem) -> Unit,
    onDiscarded: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var asking by remember(itemId) { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ scope.launch { fix.open(itemId) } }, Modifier.heightIn(min = TOUCH_TARGET).testTag("item-edit")) {
            Text("Editar")
        }
        TextButton({ asking = true }, Modifier.heightIn(min = TOUCH_TARGET).testTag("item-discard")) {
            Text("Descartar")
        }
    }
    fix.problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("item-problem")) }
    fix.editing?.let { item ->
        EditDialog(
            item,
            onSave = { changes ->
                val refused = fix.save(changes)
                if (refused == null) fix.saved(item.id)?.let { onEdited(it) }
                refused
            },
            onClose = fix::close,
        )
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Descartar este item?") },
            text = { Text(DISCARD_BODY) },
            confirmButton = {
                Button(
                    {
                        asking = false
                        scope.launch { if (fix.discard(itemId)) onDiscarded() }
                    },
                    Modifier.testTag("item-discard-confirm"),
                ) { Text("Descartar") }
            },
            dismissButton = { TextButton({ asking = false }) { Text("Cancelar") } },
        )
    }
}

/** Editing and discarding the question, once its correction is on the screen: editing shows the answer key. */
@Composable
internal fun QuestionActions(model: PraticarModel, entry: DeckEntry) {
    val itemId = entry.feedback?.itemId?.takeIf { entry.given != null } ?: return
    ItemActions(model.fix, itemId, { model.showEdited(it) }, { model.drop(itemId) })
}
