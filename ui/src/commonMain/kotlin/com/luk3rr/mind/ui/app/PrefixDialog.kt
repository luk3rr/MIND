/*
 * Filename: PrefixDialog.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.planning.SubjectView
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

/** What saving [typed] as the prefix of a board would do to the identifiers of its cards. */
internal fun prefixEffect(subject: SubjectView, typed: String): String {
    val prefix = typed.trim().uppercase()
    val count = subject.tasks.size
    return when {
        prefix.isEmpty() ->
            if (subject.prefix == null) "Sem prefixo, os cards não têm ID." else "Os cards deixam de mostrar ID."

        subject.tasks.any { it.number != null } -> "Os números são mantidos, com o prefixo $prefix."

        count == 0 -> "Os próximos cards serão $prefix-1, $prefix-2…"

        count == 1 -> "1 card receberá $prefix-1."

        else -> "$count cards receberão $prefix-1 a $prefix-$count."
    }
}

/** Where the prefix of the identifiers of the cards of a board is written. */
@Composable
internal fun PrefixDialog(model: PlanningModel, editor: PrefixEditor) {
    val subject = model.plan?.subject(editor.subjectUid) ?: return
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = model.boards::close,
        title = { Text("Prefixo dos cards") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                OutlinedTextField(
                    editor.prefix,
                    { editor.prefix = it.uppercase() },
                    Modifier.fillMaxWidth().testTag("prefix-field"),
                    label = { Text("Prefixo (ex.: PORT)") },
                    singleLine = true,
                    onConfirm = { if (model.canWrite) scope.launch { model.boards.savePrefix() } },
                )
                Text(
                    prefixEffect(subject, editor.prefix),
                    Modifier.testTag("prefix-effect"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Problem(model, "prefix-problem")
            }
        },
        confirmButton = {
            Button(
                { scope.launch { model.boards.savePrefix() } },
                Modifier.testTag("prefix-save"),
                enabled = model.canWrite,
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(model.boards::close, Modifier.testTag("prefix-cancel")) { Text("Cancelar") } },
    )
}
