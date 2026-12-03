/*
 * Filename: PdfSourceJson.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The `pdfSource` of the contract: where a quote can be checked in the original PDF, or `null` when the item has no
 * page or its material is not a PDF ([material] is then `null`).
 */
internal fun pdfSourceJson(material: Int?, page: Int?, quote: String): JsonObject? = if (material == null ||
    page == null
) {
    null
} else {
    JsonObject(
        mapOf("materialId" to JsonPrimitive(material), "page" to JsonPrimitive(page), "quote" to JsonPrimitive(quote)),
    )
}
