/*
 * Filename: SeeInPdf.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Opens the reader of a PDF over the screen that asked; `null` where PDFs cannot be shown. */
val LocalPdfReader = staticCompositionLocalOf<((ReaderTarget) -> Unit)?> { null }

/** The page of a PDF a card, a question or an answer cites, from the `pdfSource` object of the contract. */
internal fun pdfTarget(source: JsonElement?): ReaderTarget? {
    val fields = source as? JsonObject ?: return null
    val material = (fields["materialId"] as? JsonPrimitive)?.intOrNull ?: return null
    val page = (fields["page"] as? JsonPrimitive)?.intOrNull ?: return null
    return ReaderTarget(material, page, (fields["quote"] as? JsonPrimitive)?.content)
}

/** A passage of a material to be shown in its list of chunks: by its chunk, or else by its page and quote. */
data class ChunkTarget(val materialId: Int, val chunkId: Int? = null, val page: Int? = null, val quote: String? = null)

/** Shows the list of chunks of a material scrolled to a passage; `null` where that screen cannot be reached. */
val LocalChunkViewer = staticCompositionLocalOf<((ChunkTarget) -> Unit)?> { null }

/** The materials whose original is not on this device, so there is no PDF of theirs to see. */
val LocalMissingOriginals = staticCompositionLocalOf<Set<Int>> { emptySet() }

/**
 * The two ways to a cited passage, the same everywhere: "Ver trecho" (the list of chunks, at the passage) and "Ver no
 * PDF" (the reader, on its page). [pdf] is `null` when the passage has no page of a PDF; [chunk] is needed only when
 * the passage is not the one of [pdf].
 */
@Composable
internal fun SourceActions(
    pdf: ReaderTarget?,
    tag: String,
    chunk: ChunkTarget? = pdf?.let { ChunkTarget(it.materialId, page = it.page, quote = it.quote) },
    chunkTag: String = "see-chunk-$tag",
) {
    val view = LocalChunkViewer.current
    if (view != null && chunk != null) {
        TextButton({ view(chunk) }, Modifier.heightIn(min = TOUCH_TARGET).testTag(chunkTag)) { Text("Ver trecho") }
    }
    val open = LocalPdfReader.current
    if (pdf == null || open == null || pdf.materialId in LocalMissingOriginals.current) return
    TextButton({ open(pdf) }, Modifier.heightIn(min = TOUCH_TARGET).testTag("see-pdf-$tag")) { Text("Ver no PDF") }
    LocalPdfWindow.current?.let { window ->
        TextButton({ window(pdf) }, Modifier.heightIn(min = TOUCH_TARGET).testTag("see-pdf-$tag-window")) {
            Text("Abrir em nova janela")
        }
    }
}
