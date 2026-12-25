/*
 * Filename: StudyNewItem.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

/**
 * Writing a new item from a study screen: the button for its header, or `null` where the app cannot write. The form
 * opens over the screen, on a question for [question] and on a card otherwise.
 */
@Composable
internal fun newItemButton(novo: NovoItemModel, canWrite: Boolean, question: Boolean): (@Composable () -> Unit)? {
    if (!canWrite) return null
    val scope = rememberCoroutineScope()
    if (novo.open) NovoItemDialog(novo)
    return {
        OutlinedButton(
            {
                scope.launch {
                    novo.start()
                    novo.isQuestion = question
                }
            },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-open"),
        ) { Text("Novo item") }
    }
}

/** What was created, until another item is started or the screen is left. */
@Composable
internal fun NewItemNotice(novo: NovoItemModel) {
    DisposableEffect(novo) { onDispose { novo.dismissCreated() } }
    novo.created?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("novo-created")) }
}
