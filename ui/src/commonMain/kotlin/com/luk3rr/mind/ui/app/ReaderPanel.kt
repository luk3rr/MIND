/*
 * Filename: ReaderPanel.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The dialog that is up over the reader: the form of a new item, the generation or the choice of an item. */
@Composable
internal fun ReaderDialogs(model: ReaderModel, novo: NovoItemModel, scope: CoroutineScope) {
    val generation = model.generation
    if (novo.open) {
        NovoItemDialog(novo)
    } else if (generation != null) {
        SelectionGenerationDialog(
            generation,
            scope,
            onEdit = { row ->
                scope.launch {
                    novo.startFromDraft(
                        row.suggestion,
                        generation.materialId,
                        generation.page,
                        generation.lastPage,
                    ) { input, created ->
                        generation.saved(row.id, input, created)
                    }
                }
            },
            onClose = model::closeGeneration,
        )
    } else {
        model.selection.attachment?.let {
            PictureAttachmentDialog(it, model.selection::finishAttaching, model.selection::stopAttaching)
        }
    }
}
