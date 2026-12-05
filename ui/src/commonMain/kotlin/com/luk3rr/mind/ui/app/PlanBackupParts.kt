/*
 * Filename: PlanBackupParts.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.PlanningCounts
import com.luk3rr.mind.core.planning.PlanningImport
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val LABEL_WIDTH = 140.dp
private val COUNT_WIDTH = 80.dp

/** The menu of the backup of the planning; nothing where the device cannot name or choose a file. */
@Composable
internal fun PlanBackupMenu(model: PlanningModel) {
    val save = LocalBackupSaver.current
    val choose = LocalBackupChooser.current
    if (save == null && choose == null) return
    val scope = rememberCoroutineScope()
    val idle = !model.backup.busy && !model.saving
    ActionMenu(
        listOfNotNull(
            save?.let {
                MenuAction("Exportar backup", "plan-export", idle) { scope.launch { model.backup.export(it) } }
            },
            choose?.let {
                MenuAction("Importar backup…", "plan-import", model.canWrite) {
                    scope.launch { model.backup.choose(it) }
                }
            },
        ),
        "plan-more",
    )
}

/** The way to a backup where there is no menu: an empty planning, or one that could not be opened. */
@Composable
internal fun ImportBackupButton(model: PlanningModel) {
    val choose = LocalBackupChooser.current ?: return
    val scope = rememberCoroutineScope()
    // A planning that could not be opened does not say whether it may be written; the core refuses it then.
    val enabled = !model.backup.busy && !model.saving && model.plan?.writable != false
    OutlinedButton(
        { scope.launch { model.backup.choose(choose) } },
        Modifier.testTag("plan-import-here"),
        enabled = enabled,
    ) { Text("Importar backup") }
}

/** What the last backup of the planning did, or why it was refused. */
@Composable
internal fun PlanBackupNotices(backup: PlanBackupActions) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        if (backup.busy) Text("Lendo ou gravando o backup…", color = LocalPalette.current.muted)
        backup.notice?.let { Notice(it, LocalPalette.current.success, Modifier.testTag("plan-backup-notice")) }
        backup.problem?.let { Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("plan-backup-error")) }
    }
}

/** One thing a planning holds, here and in the file. */
private data class CountLine(val what: String, val here: Int?, val file: Int)

private fun lines(found: PlanningImport): List<CountLine> {
    fun line(what: String, count: (PlanningCounts) -> Int) =
        CountLine(what, found.current?.let(count), count(found.incoming))
    return listOf(
        line("Assuntos na fila") { it.queued },
        line("Assuntos concluídos") { it.concluded },
        line("Tarefas") { it.tasks },
    )
}

private fun columns(found: PlanningImport): List<TableColumn<CountLine>> = listOfNotNull(
    TableColumn("", LABEL_WIDTH, grow = 1f, primary = true) { Text(it.what) },
    TableColumn<CountLine>("Aqui", COUNT_WIDTH, numeric = true, primary = true) { Text("${it.here}") }
        .takeIf { found.current != null },
    TableColumn("No arquivo", COUNT_WIDTH, numeric = true, primary = true) { Text("${it.file}") },
)

private fun origin(offer: ImportOffer): String {
    val file = offer.fileName?.let { "Arquivo $it" } ?: "Backup"
    val day = offer.found.exportedDay?.split('-')?.reversed()?.joinToString("/")
    return if (day == null) "$file." else "$file, exportado em $day."
}

private fun consequence(found: PlanningImport): String {
    val kept = "na pasta planning-backups/ dos dados (ficam as 5 cópias mais recentes). Workspaces não mudam."
    return when {
        found.unreadable ->
            "O planejamento daqui não pode ser lido. Ele é trocado pelo do arquivo, e antes é guardado $kept"

        found.replaces ->
            "Todo o planejamento deste aparelho é trocado pelo do arquivo. Antes, o atual é guardado $kept"

        else -> "Workspaces não mudam."
    }
}

/** Asks before a backup takes the place of the planning, with what is here beside what the file brings. */
@Composable
internal fun ImportPlanDialog(model: PlanningModel, offer: ImportOffer) {
    val scope = rememberCoroutineScope()
    val replaces = offer.found.replaces
    AlertDialog(
        onDismissRequest = { scope.launch { model.backup.cancel() } },
        title = { Text(if (replaces) "Substituir o planejamento?" else "Importar o planejamento?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Space.m)) {
                Text(origin(offer), Modifier.testTag("import-origin"))
                DataTable(columns(offer.found), lines(offer.found), { it.what })
                Text(consequence(offer.found), Modifier.testTag("import-text"), color = LocalPalette.current.muted)
            }
        },
        confirmButton = {
            Button(
                { scope.launch { model.backup.confirm() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("import-confirm"),
                colors = if (replaces) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(if (replaces) "Substituir" else "Importar") }
        },
        dismissButton = {
            TextButton({ scope.launch { model.backup.cancel() } }, Modifier.testTag("import-cancel")) {
                Text("Cancelar")
            }
        },
    )
}
