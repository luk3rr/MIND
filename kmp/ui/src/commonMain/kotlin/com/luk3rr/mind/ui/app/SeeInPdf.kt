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
import androidx.compose.ui.unit.dp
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

/** "Ver no PDF": shown only when there is a page to see and a reader to show it. */
@Composable
internal fun SeeInPdf(target: ReaderTarget?, tag: String) {
    val open = LocalPdfReader.current
    if (target == null || open == null) return
    TextButton({ open(target) }, Modifier.heightIn(min = TOUCH_TARGET).testTag(tag)) { Text("Ver no PDF") }
    LocalPdfWindow.current?.let { window ->
        TextButton({ window(target) }, Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-window")) {
            Text("PDF em nova janela")
        }
    }
}
