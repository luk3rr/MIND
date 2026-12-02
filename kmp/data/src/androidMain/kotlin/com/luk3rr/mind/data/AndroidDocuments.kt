/*
 * Filename: AndroidDocuments.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.MaterialExtractor
import com.luk3rr.mind.core.ingestion.WebPages

internal actual fun documentReader(dataDir: String): MaterialExtractor =
    DocumentReader(mapOf("docx" to ::readDocx, "url" to ::readPage))

internal actual fun webPages(): WebPages = JvmWebPages
