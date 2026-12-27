/*
 * Filename: PdfScreen.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier

/** The reader showing one of the open PDFs, with the tabs of all of them over it. */
@Composable
internal fun PdfScreen(model: AppModel, pdf: OpenPdf, keyboardHints: Boolean, modifier: Modifier = Modifier) {
    val session = pdf.session ?: return
    val book = pdf.key is PdfKey.Book
    // A book may be shown before the catalog was ever read, which is what says whether the app may write.
    if (book) LaunchedEffect(model.acervo) { if (model.acervo.view == null) model.acervo.load() }
    val canWrite = if (book) model.acervo.view?.canWrite == true else !model.readOnly
    key(session) {
        ReaderScreen(session.model, session.novo, canWrite, keyboardHints, modifier, model.pdfs.view) {
            PdfHeader(model, pdf, keyboardHints)
        }
    }
}
