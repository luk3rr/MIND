/*
 * Filename: DocumentReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.Extraction
import com.luk3rr.mind.core.ingestion.MaterialExtractor

/** Reads one kind of file. */
internal typealias Reading = (bytes: ByteArray, progress: (Double, String) -> Unit) -> Extraction

/** The readers a platform has, by kind of material. */
internal class DocumentReader(private val readers: Map<String, Reading>) : MaterialExtractor {
    override fun supports(kind: String) = kind in readers

    override suspend fun extract(kind: String, bytes: ByteArray, progress: (Double, String) -> Unit): Extraction =
        readers.getValue(kind)(bytes, progress)
}
