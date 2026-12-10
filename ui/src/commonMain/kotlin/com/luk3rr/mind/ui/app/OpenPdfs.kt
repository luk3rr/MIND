/*
 * Filename: OpenPdfs.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What tells one open PDF from another: opening the same one again goes to its tab. */
sealed interface PdfKey {
    data class Material(val workspaceId: Int, val materialId: Int) : PdfKey

    data class Book(val uid: String) : PdfKey
}

/** The reading of one open PDF: it lives as long as the tab, so page, zoom, search and selection are kept. */
class PdfSession(val model: ReaderModel, val novo: NovoItemModel)

/** One PDF of the list of open ones. */
class OpenPdf(
    val key: PdfKey,
    /** Where it comes from, told in the list: the Acervo or the name of the workspace. */
    val origin: String,
    private val firstTitle: String,
) {
    /** `null` until the PDF is shown for the first time. */
    var session: PdfSession? by mutableStateOf(null)

    /** The session once its document answered. */
    private val read: ReaderModel? get() = session?.model?.takeIf { it.info != null }

    val title: String get() = read?.info?.title ?: firstTitle
    val page: Int? get() = read?.page
    val total: Int? get() = read?.total
}

/**
 * The PDFs the person has open, from books and materials alike, and which one is on screen. Only the one on screen is
 * drawn: the others keep their state, not their pages.
 */
class OpenPdfs {
    val tabs = mutableStateListOf<OpenPdf>()

    /** The tab last shown, which stays chosen while the reader is out of sight. */
    var current: OpenPdf? by mutableStateOf(null)
        private set

    private var showing by mutableStateOf(false)

    /** The PDF the reader is showing; `null` while the app shows its own screens. */
    val visible: OpenPdf? get() = current.takeIf { showing }

    fun find(key: PdfKey): OpenPdf? = tabs.firstOrNull { it.key == key }

    /** The tab of [key], added at the end when it is not open yet. */
    fun tab(key: PdfKey, origin: String, title: String): OpenPdf =
        find(key) ?: OpenPdf(key, origin, title).also(tabs::add)

    fun show(pdf: OpenPdf) {
        current = pdf
        showing = true
    }

    fun hide() {
        showing = false
    }

    /** Takes [pdf] out of the list; the one that takes its place when it was the one on screen. */
    fun remove(pdf: OpenPdf): OpenPdf? {
        val at = tabs.indexOf(pdf)
        if (at < 0) return null
        val shown = visible === pdf
        tabs.removeAt(at)
        if (current !== pdf) return null
        current = tabs.getOrNull(at.coerceAtMost(tabs.lastIndex))
        if (current == null) showing = false
        return current.takeIf { shown }
    }

    /** The tab [by] places after the current one, going round. */
    fun after(by: Int): OpenPdf? {
        if (tabs.isEmpty()) return null
        val at = tabs.indexOf(current).coerceAtLeast(0)
        return tabs[(at + by).mod(tabs.size)]
    }

    fun clear() {
        tabs.clear()
        current = null
        showing = false
    }
}
