/*
 * Filename: DiscardDialog.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton

/** How the question of a discard names one item of a [kind], "card" or "question". */
internal fun discardName(kind: String): String = if (kind == "question") "esta questão" else "este card"

/** What the question of a discard calls [count] selected items. */
internal fun discardSelection(count: Int): String = if (count == 1) "1 item" else "$count itens"

/**
 * The one confirmation of every "Descartar" of an item, so that a press by mistake changes nothing. [what] completes
 * "Descartar …?" and [many] says whether it is more than one.
 */
@Composable
internal fun DiscardDialog(what: String, many: Boolean, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Descartar $what?") },
        text = {
            val subject = if (many) "Eles saem" else "Ele sai"
            val restore = if (many) "restaurá-los" else "restaurá-lo"
            Text(
                "$subject do estudo e da prática. O histórico de respostas é mantido e você pode $restore em " +
                    "Itens, na situação \"Descartados\".",
                Modifier.testTag("discard-text"),
            )
        },
        confirmButton = {
            DangerButton(
                {
                    onClose()
                    onConfirm()
                },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("discard-confirm"),
                confirm = true,
            ) { Text("Descartar") }
        },
        dismissButton = { TextButton(onClose, Modifier.testTag("discard-cancel")) { Text("Cancelar") } },
    )
}
