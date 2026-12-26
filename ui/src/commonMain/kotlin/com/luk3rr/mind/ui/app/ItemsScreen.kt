/*
 * Filename: ItemsScreen.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.listing.ItemFilter
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import kotlinx.coroutines.launch

/** The two screens about the items themselves: the review of the generations and the list of everything. */
@Composable
internal fun ItemsSections(section: Section, models: ShellModels, canWrite: Boolean) {
    if (section == Section.ITENS) {
        ItemsScreen(models.items, models.novoItem, models.importer, canWrite)
    } else {
        RevisaoScreen(models.revisao, models.novoItem, models.importer, canWrite)
    }
}

/** The list of all items of the workspace, with filters, search, pages and changes to many items at once. */
@Composable
fun ItemsScreen(model: ItemsModel, novo: NovoItemModel, importer: ImportModel, canWrite: Boolean) {
    val scope = rememberCoroutineScope()
    // Asked again on every visit and after something new was written or imported.
    val revision = LocalDataRevision.current
    LaunchedEffect(model, importer.active, novo.created, revision) { model.load() }
    if (importer.active) {
        ImportScreen(importer, back = "‹ Itens") {
            scope.launch {
                importer.close()
                // Only what was just imported: the other filters would hide part of it.
                model.change(ItemFilter(origin = "import"))
            }
        }
        return
    }
    val scroll = rememberScrollState()
    LaunchedEffect(model.position.page) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Itens", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        Text(
            "Todos os cards e questões, de qualquer geração. Selecione vários para agir de uma vez.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (canWrite) NewItems(novo, importer)
        novo.created?.let { Notice(it, MaterialTheme.colorScheme.primary, Modifier.testTag("novo-created")) }
        model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
        if (model.loaded) ItemCatalogList(model, canWrite)
    }
    if (novo.open) NovoItemDialog(novo)
    model.fix.editing?.let { item ->
        EditDialog(item, model::save, model.fix::close, saved = { model.fix.saved(item.id) })
    }
}

/** The ways to add items: writing one or importing a spreadsheet. The same in the list of items and in the review. */
@Composable
internal fun NewItems(novo: NovoItemModel, importer: ImportModel) {
    val scope = rememberCoroutineScope()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button({ scope.launch { novo.start() } }, Modifier.heightIn(min = TOUCH_TARGET).testTag("novo-open")) {
            Text("Novo item")
        }
        if (LocalFileChooser.current != null) {
            OutlinedButton(importer::open, Modifier.heightIn(min = TOUCH_TARGET).testTag("import-open")) {
                Text("Importar planilha")
            }
        }
    }
}
