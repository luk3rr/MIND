/*
 * Filename: DetailsDialog.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space

private val LABEL_WIDTH = 100.dp

/** Everything about one material or book: its name, its facts in two columns, "Fechar" and, when it can be, "Abrir". */
@Composable
internal fun DetailsDialog(
    title: String,
    tag: String,
    closeTag: String,
    openTag: String,
    open: (() -> Unit)?,
    onClose: () -> Unit,
    facts: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag(tag),
                verticalArrangement = Arrangement.spacedBy(Space.s),
                content = facts,
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextButton(onClose, Modifier.testTag(closeTag)) { Text("Fechar") }
                open?.let { run ->
                    Button({
                        onClose()
                        run()
                    }, Modifier.testTag(openTag)) { Text("Abrir") }
                }
            }
        },
    )
}

/** One line of the details: what it is and, beside it, the value and what is done about it. */
@Composable
internal fun Fact(label: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(LABEL_WIDTH), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/** What a list with nothing to show says, with the way out under it when there is one. */
@Composable
internal fun EmptyState(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.xl), verticalArrangement = Arrangement.spacedBy(Space.s), content = content)
    }
}
