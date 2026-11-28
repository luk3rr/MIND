/*
 * Filename: ReaderScreen.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.strokes.Stroke
import com.luk3rr.mind.ui.reader.AnnotationHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TOOLBAR_GAP_DP = 8

/**
 * Proof of concept of the reader: one PDF page at a time, drawn over with the stylus. The ink lives only in
 * memory; fingers scroll the page and never draw.
 */
@Composable
fun ReaderScreen(document: PdfDocument) {
    val history = remember { AnnotationHistory<Stroke>() }
    var revision by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(0) }
    var tool by remember { mutableStateOf(InkTool.PEN) }
    // `revision` is read here so the toolbar and the page follow every change of the history.
    val strokes = remember(revision, page) { history.strokes(page) }
    val canUndo = remember(revision) { history.canUndo }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Toolbar(
                page = page,
                pageCount = document.pageCount,
                tool = tool,
                canUndo = canUndo,
                strokeCount = strokes.size,
                onPage = { page = it },
                onTool = { tool = it },
                onUndo = {
                    if (history.undo()) revision++
                },
            )
            PageWithInk(
                document = document,
                page = page,
                tool = tool,
                strokes = strokes,
                onDrawn = {
                    history.add(page, it)
                    revision++
                },
                onErased = {
                    history.erase(page, it)
                    revision++
                },
            )
        }
    }
}

@Composable
private fun Toolbar(
    page: Int,
    pageCount: Int,
    tool: InkTool,
    canUndo: Boolean,
    strokeCount: Int,
    onPage: (Int) -> Unit,
    onTool: (InkTool) -> Unit,
    onUndo: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(TOOLBAR_GAP_DP.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(TOOLBAR_GAP_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = { onPage(page - 1) }, enabled = page > 0) { Text("Anterior") }
        Text("Página ${page + 1} de $pageCount")
        OutlinedButton(onClick = { onPage(page + 1) }, enabled = page < pageCount - 1) { Text("Próxima") }
        FilterChip(selected = tool == InkTool.PEN, onClick = { onTool(InkTool.PEN) }, label = { Text("Caneta") })
        FilterChip(selected = tool == InkTool.ERASER, onClick = {
            onTool(InkTool.ERASER)
        }, label = { Text("Borracha") })
        Button(onClick = onUndo, enabled = canUndo) { Text("Desfazer") }
        Text("Traços na página: $strokeCount")
    }
}

@Composable
private fun PageWithInk(
    document: PdfDocument,
    page: Int,
    tool: InkTool,
    strokes: List<Stroke>,
    onDrawn: (Stroke) -> Unit,
    onErased: (List<Stroke>) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        var bitmap by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(page, widthPx) {
            bitmap = withContext(Dispatchers.Default) { document.render(page, widthPx) }
        }
        val current = bitmap
        if (current != null) {
            val heightDp = with(LocalDensity.current) { current.height.toDp() }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                AndroidView(
                    factory = { InkPageView(it) },
                    modifier = Modifier.fillMaxWidth().height(heightDp),
                    update = { view ->
                        view.setPage(current)
                        view.tool = tool
                        view.onStrokeDrawn = onDrawn
                        view.onStrokesErased = onErased
                        view.strokes = strokes
                    },
                )
            }
        }
    }
}
