/*
 * Filename: IntervalsTable.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.SessionInfo
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.DangerButton
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.actionColumn
import com.luk3rr.mind.ui.controls.textColumn
import com.luk3rr.mind.ui.theme.Space

private val DAY_WIDTH = 90.dp
private val SOURCE_WIDTH = 70.dp
private val DURATION_WIDTH = 72.dp
private val NAME_WIDTH = 110.dp
private val ACTION_WIDTH = 64.dp

/** The latest intervals of study, each of which can be deleted. */
@Composable
internal fun Intervals(sessions: List<SessionInfo>, canWrite: Boolean, onDelete: (SessionInfo) -> Unit) {
    val columns = listOfNotNull(
        textColumn<SessionInfo>("Data", DAY_WIDTH, primary = true) { it.day },
        textColumn("Atividade", SOURCE_WIDTH, primary = true) { sourceLabel(it.source) },
        textColumn("Duração", DURATION_WIDTH, numeric = true, primary = true) { formatClock(it.seconds) },
        textColumn("Tópico", NAME_WIDTH, grow = 1f) { it.topicName ?: "—" },
        textColumn("Material", NAME_WIDTH, grow = 1f) { it.materialTitle ?: "—" },
        actionColumn<SessionInfo>(ACTION_WIDTH) { session ->
            DangerButton({ onDelete(session) }) { Text("Apagar") }
        }.takeIf { canWrite },
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Últimos intervalos", style = MaterialTheme.typography.titleMedium)
            if (sessions.isEmpty()) {
                Text("Nenhum intervalo registrado ainda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                // The ids of the reading of books are apart from the ones of the workspace.
                DataTable(
                    columns,
                    sessions,
                    { "${it.bookUid.orEmpty()}:${it.id}" },
                    rowTag = { "interval-${it.bookUid?.let { book -> "$book-" }.orEmpty()}${it.id}" },
                )
            }
        }
    }
}
