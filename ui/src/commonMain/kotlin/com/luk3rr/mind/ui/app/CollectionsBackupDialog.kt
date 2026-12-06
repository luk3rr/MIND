/*
 * Filename: CollectionsBackupDialog.kt
 * Created on: December 6, 2026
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
import com.luk3rr.mind.core.collections.CollectionsCounts
import com.luk3rr.mind.core.collections.CollectionsImport
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.DataTable
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TableColumn
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.launch

private val LABEL_WIDTH = 140.dp
private val COUNT_WIDTH = 80.dp

/** Export and import of the collections, in one dialog; the import asks again before it replaces anything. */
@Composable
internal fun CollectionsBackupDialog(backup: CollectionsBackupActions, writable: Boolean, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val save = LocalBackupSaver.current
    val choose = LocalBackupChooser.current
    val offer = backup.offer
    if (offer != null) {
        ImportCollectionsDialog(backup, offer)
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Backup das coleções") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    "O backup guarda só as coleções e os workspaces que há em cada uma. Os workspaces e o " +
                        "planejamento têm os seus próprios backups.",
                )
                if (backup.busy) Text("Lendo ou gravando o backup…", color = LocalPalette.current.muted)
                backup.notice?.let { Notice(it, LocalPalette.current.success, Modifier.testTag("collections-notice")) }
                backup.problem?.let {
                    Notice(it, MaterialTheme.colorScheme.error, Modifier.testTag("collections-error"))
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                save?.let {
                    OutlinedButton(
                        { scope.launch { backup.export(it) } },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("collections-export"),
                        enabled = !backup.busy,
                    ) { Text("Exportar backup") }
                }
                choose?.let {
                    OutlinedButton(
                        { scope.launch { backup.choose(it) } },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("collections-import"),
                        enabled = !backup.busy && writable,
                    ) { Text("Importar backup…") }
                }
            }
        },
        dismissButton = { TextButton(onClose, Modifier.testTag("collections-backup-close")) { Text("Fechar") } },
    )
}

private data class CollectionsCountLine(val what: String, val here: Int?, val file: Int)

private fun lines(found: CollectionsImport): List<CollectionsCountLine> {
    fun line(what: String, count: (CollectionsCounts) -> Int) =
        CollectionsCountLine(what, found.current?.let(count), count(found.incoming))
    return listOf(
        line("Coleções") { it.collections },
        line("Vínculos") { it.links },
    )
}

private fun columns(found: CollectionsImport): List<TableColumn<CollectionsCountLine>> = listOfNotNull(
    TableColumn("", LABEL_WIDTH, grow = 1f, primary = true) { Text(it.what) },
    TableColumn<CollectionsCountLine>("Aqui", COUNT_WIDTH, numeric = true, primary = true) { Text("${it.here}") }
        .takeIf { found.current != null },
    TableColumn("No arquivo", COUNT_WIDTH, numeric = true, primary = true) { Text("${it.file}") },
)

private fun origin(offer: CollectionsOffer): String {
    val file = offer.fileName?.let { "Arquivo $it" } ?: "Backup"
    val day = offer.found.exportedDay?.split('-')?.reversed()?.joinToString("/")
    return if (day == null) "$file." else "$file, exportado em $day."
}

private fun consequence(found: CollectionsImport): String {
    val kept = "na pasta collections-backups/ dos dados (ficam as 5 cópias mais recentes). Workspaces não mudam."
    return when {
        found.unreadable ->
            "As coleções daqui não podem ser lidas. Elas são trocadas pelas do arquivo, e antes são guardadas $kept"

        found.current != null ->
            "Todas as coleções deste aparelho são trocadas pelas do arquivo. Antes, as atuais são guardadas $kept"

        else -> "Workspaces não mudam."
    }
}

/** Asks before a backup takes the place of the collections, with what is here beside what the file brings. */
@Composable
private fun ImportCollectionsDialog(backup: CollectionsBackupActions, offer: CollectionsOffer) {
    val scope = rememberCoroutineScope()
    val replaces = offer.found.current != null || offer.found.unreadable
    AlertDialog(
        onDismissRequest = { scope.launch { backup.cancel() } },
        title = { Text(if (replaces) "Substituir as coleções?" else "Importar as coleções?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Space.m)) {
                Text(origin(offer), Modifier.testTag("collections-import-origin"))
                DataTable(columns(offer.found), lines(offer.found), { it.what })
                Text(
                    consequence(offer.found),
                    Modifier.testTag("collections-import-text"),
                    color = LocalPalette.current.muted,
                )
            }
        },
        confirmButton = {
            Button(
                { scope.launch { backup.confirm() } },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("collections-import-confirm"),
                colors = if (replaces) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(if (replaces) "Substituir" else "Importar") }
        },
        dismissButton = {
            TextButton({ scope.launch { backup.cancel() } }, Modifier.testTag("collections-import-cancel")) {
                Text("Cancelar")
            }
        },
    )
}
