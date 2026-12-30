/*
 * Filename: PdfTabs.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.controls.ActionMenu
import com.luk3rr.mind.ui.controls.ContextMenuArea
import com.luk3rr.mind.ui.controls.MenuAction
import com.luk3rr.mind.ui.controls.NameTip
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.controls.onMiddleClick
import com.luk3rr.mind.ui.controls.rememberCutText
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Below this width the header of the reader has no room for tabs: only the title and the list. */
private val TABS_WIDTH = 600.dp

/** Below this width the way back is only its sign, which leaves the title some room. */
private val BACK_WIDTH = 440.dp
private val TAB_WIDTH = 190.dp
private val TAB_SHAPE = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)

/** What the person does with the open PDFs from the tabs and the list. */
internal class PdfActions(private val model: AppModel, private val scope: CoroutineScope) {
    val pdfs get() = model.pdfs

    fun select(pdf: OpenPdf) {
        scope.launch { model.selectPdf(pdf) }
    }

    fun close(pdf: OpenPdf) {
        scope.launch { model.closePdf(pdf) }
    }

    fun closeAll() {
        scope.launch { model.closeAllPdfs() }
    }

    fun pickAnother() {
        pdfs.picking = true
    }

    fun movedToWindow(pdf: OpenPdf) {
        scope.launch { model.movedToWindow(pdf) }
    }
}

internal val LocalPdfActions = staticCompositionLocalOf<PdfActions?> { null }

/** Where a PDF is: the page, once the document was read. */
private fun placeOf(pdf: OpenPdf): String =
    listOfNotNull(pdf.origin, pdf.page?.let { "pág. $it de ${pdf.total}" }).joinToString(" · ")

/** The button of the top right corner that lists the open PDFs; nothing while none is open. */
@Composable
internal fun PdfMenu() {
    val actions = LocalPdfActions.current ?: return
    val tabs = actions.pdfs.tabs
    if (tabs.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }, Modifier.testTag("pdfs-open")) { Text("Abertos (${tabs.size})") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                { Text("+ Abrir outro PDF", color = MaterialTheme.colorScheme.primary) },
                {
                    open = false
                    actions.pickAnother()
                },
                Modifier.testTag("pdfs-add"),
            )
            HorizontalDivider()
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            tabs.toList().forEachIndexed { at, pdf ->
                val shown = actions.pdfs.visible === pdf
                DropdownMenuItem(
                    {
                        val cut = rememberCutText(pdf.title)
                        NameTip(pdf.title, cut) {
                            Column(Modifier.widthIn(max = 280.dp)) {
                                val colors = MaterialTheme.colorScheme
                                Text(
                                    pdf.title,
                                    color = if (shown) colors.primary else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = cut::read,
                                )
                                val small = MaterialTheme.typography.bodySmall
                                Text(placeOf(pdf), color = muted, style = small, maxLines = 1)
                            }
                        }
                    },
                    {
                        open = false
                        actions.select(pdf)
                    },
                    Modifier.testTag("pdfs-item-$at"),
                    trailingIcon = {
                        TextButton({ actions.close(pdf) }, closing(pdf).testTag("pdfs-close-$at")) { Text("×") }
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                { Text("Fechar todos") },
                {
                    open = false
                    actions.closeAll()
                },
                Modifier.testTag("pdfs-close-all"),
            )
        }
    }
}

/** What a screen reader says for the × of a PDF. */
private fun closing(pdf: OpenPdf) = Modifier.semantics { contentDescription = "Fechar ${pdf.title}" }

/** [content] at the left and the list of open PDFs at the top right corner. */
@Composable
internal fun SectionRow(content: @Composable () -> Unit) {
    if (LocalPdfActions.current?.pdfs?.tabs.isNullOrEmpty()) {
        content()
        return
    }
    Row(
        Modifier.fillMaxWidth().background(LocalPalette.current.frame),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { content() }
        Box(Modifier.padding(horizontal = Space.s, vertical = Space.xs)) { PdfMenu() }
    }
}

/** The header of the reader inside the app: the way back, the tabs, the list and what to do with this PDF. */
@Composable
internal fun PdfHeader(model: AppModel, pdf: OpenPdf, keyboardHints: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tabs = maxWidth >= TABS_WIDTH
        val back = if (maxWidth >= BACK_WIDTH) "‹ Voltar" else "‹"
        Row(
            Modifier.fillMaxWidth().background(LocalPalette.current.frame).padding(horizontal = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(model::hidePdf, Modifier.heightIn(min = TOUCH_TARGET).testTag("reader-back")) {
                Text(back)
            }
            // The button of another PDF goes right after what names the open ones, and stays in sight when they slide.
            Row(
                Modifier.weight(1f).align(if (tabs) Alignment.Bottom else Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tabs) {
                    PdfTabs(model, Modifier.weight(1f, fill = false))
                } else {
                    val cut = rememberCutText(pdf.title)
                    NameTip(pdf.title, cut, Modifier.weight(1f, fill = false)) {
                        Text(
                            pdf.title,
                            Modifier.testTag("pdf-title"),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = cut::read,
                        )
                    }
                }
                AnotherPdfButton()
            }
            ReadingButton(
                model.pdfs.view,
                enabled = pdf.session?.model?.info != null,
                keyboardHints = keyboardHints,
                short = !tabs,
            )
            PdfMenu()
            PdfMore(model, pdf)
        }
    }
}

@Composable
private fun AnotherPdfButton() {
    val actions = LocalPdfActions.current ?: return
    TextButton(
        actions::pickAnother,
        Modifier.heightIn(min = TOUCH_TARGET).widthIn(min = TOUCH_TARGET).testTag("pdf-add")
            .semantics { contentDescription = "Abrir outro PDF" },
    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
}

/** What is done with the PDF on screen besides reading it. */
@Composable
private fun PdfMore(model: AppModel, pdf: OpenPdf) {
    val actions = LocalPdfActions.current ?: return
    val reader = pdf.session?.model ?: return
    val scope = rememberCoroutineScope()
    val window = newWindowOf(model, pdf)
    val menu = listOfNotNull(
        window?.let { open ->
            MenuAction("Abrir em nova janela", "reader-new-window") {
                open()
                actions.movedToWindow(pdf)
            }
        },
        MenuAction("Abrir no sistema", "reader-original") { scope.launch { reader.openOriginal() } }
            .takeIf { reader.opensOriginals },
    )
    if (menu.isNotEmpty()) ActionMenu(menu, "reader-more")
}

/** Opens the PDF in a window of its own, where the platform has windows. */
@Composable
private fun newWindowOf(model: AppModel, pdf: OpenPdf): (() -> Unit)? {
    if (LocalReaderWindows.current == null) return null
    return when (val key = pdf.key) {
        is PdfKey.Book -> {
            val book = model.acervo.view?.books?.firstOrNull { it.uid == key.uid }
            book?.takeUnless { model.acervo.fixed }?.let { { model.acervo.openWindow(it) } }
        }

        is PdfKey.Material -> LocalPdfWindow.current?.let { open ->
            { open(ReaderTarget(key.materialId, pdf.page)) }
        }
    }
}

/** The tabs of the open PDFs, which slide sideways when they do not fit; the one on screen is always in sight. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PdfTabs(model: AppModel, modifier: Modifier) {
    val actions = LocalPdfActions.current ?: return
    val palette = LocalPalette.current
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        actions.pdfs.tabs.toList().forEachIndexed { at, pdf ->
            val current = actions.pdfs.visible === pdf
            val sight = remember { BringIntoViewRequester() }
            LaunchedEffect(current) { if (current) sight.bringIntoView() }
            ContextMenuArea(actions = tabMenu(model, actions, pdf, at)) {
                val cut = rememberCutText(pdf.title)
                NameTip(pdf.title, cut) {
                    Row(
                        Modifier.bringIntoViewRequester(sight).widthIn(max = TAB_WIDTH).clip(TAB_SHAPE)
                            .background(if (current) palette.background else palette.panel)
                            .selectable(current, role = Role.Tab) { actions.select(pdf) }
                            .onMiddleClick { actions.close(pdf) }
                            .heightIn(min = TOUCH_TARGET + Space.xs).padding(start = Space.m)
                            .testTag("pdf-tab-$at"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            pdf.title,
                            Modifier.weight(1f, fill = false),
                            color = if (current) palette.text else palette.muted,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = cut::read,
                        )
                        Box(
                            closing(pdf).clickable(role = Role.Button) { actions.close(pdf) }
                                .heightIn(min = TOUCH_TARGET).widthIn(min = TOUCH_TARGET).testTag("pdf-close-$at"),
                            contentAlignment = Alignment.Center,
                        ) { Text("×", color = palette.muted) }
                    }
                }
            }
        }
    }
}

/** The context menu of a tab: what "Mais" does with its PDF, and closing it. */
@Composable
private fun tabMenu(model: AppModel, actions: PdfActions, pdf: OpenPdf, at: Int): List<MenuAction> {
    val scope = rememberCoroutineScope()
    val window = newWindowOf(model, pdf)
    val reader = pdf.session?.model
    return listOfNotNull(
        window?.let { open ->
            MenuAction("Abrir em nova janela", "tab-window-$at") {
                open()
                actions.movedToWindow(pdf)
            }
        },
        reader?.takeIf { it.opensOriginals }?.let {
            MenuAction("Abrir no sistema", "tab-original-$at") { scope.launch { it.openOriginal() } }
        },
        MenuAction("Fechar", "tab-close-$at") { actions.close(pdf) },
        MenuAction("Fechar todos", "tab-close-all-$at") { actions.closeAll() },
    )
}
