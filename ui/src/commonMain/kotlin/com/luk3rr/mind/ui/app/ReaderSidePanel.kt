/*
 * Filename: ReaderSidePanel.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.Card
import com.luk3rr.mind.ui.controls.PanelRow
import com.luk3rr.mind.ui.controls.PanelTabs
import com.luk3rr.mind.ui.theme.Space

/** What the panel at the side of the pages lists. */
internal enum class SideTab(val title: String) { OUTLINE("Índice"), PAGES("Páginas") }

/** What the person chose about the side panel; while there is no choice, the room and the file decide. */
internal class ReaderSide {
    var shown: Boolean? by mutableStateOf(null)
    var tab: SideTab? by mutableStateOf(null)

    /** What is searched in the table of contents and which of its sections are folded, while the book is open. */
    var query by mutableStateOf("")
    var folded by mutableStateOf(emptySet<Int>())
}

/** The table of contents of the PDF and the list of its pages; [onPicked] is told after the person goes somewhere. */
@Composable
internal fun ReaderSidePanel(model: ReaderModel, onPicked: () -> Unit) {
    val tab = model.side.tab ?: if (model.outline.isEmpty()) SideTab.PAGES else SideTab.OUTLINE
    fun go(page: Int) {
        model.goTo(page)
        onPicked()
    }
    Card(Modifier.fillMaxSize().testTag("reader-side")) {
        PanelTabs(
            SideTab.entries.map { it.title },
            tab.ordinal,
            listOf("reader-tab-outline", "reader-tab-pages"),
        ) { model.side.tab = SideTab.entries[it] }
        Column(Modifier.padding(Space.s)) {
            when (tab) {
                SideTab.OUTLINE -> ReaderOutlinePanel(model, ::go)
                SideTab.PAGES -> Pages(model, ::go)
            }
        }
    }
}

@Composable
private fun Pages(model: ReaderModel, go: (Int) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(model.page) {
        val visible = list.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == model.page - 1 }) list.scrollToItem((model.page - 1).coerceAtLeast(0))
    }
    LazyColumn(Modifier.fillMaxSize().padding(top = Space.s).testTag("reader-page-list"), state = list) {
        items(model.total) { index ->
            PanelRow("${index + 1}", index + 1 == model.page, "reader-page-link-${index + 1}", { go(index + 1) })
        }
    }
}
