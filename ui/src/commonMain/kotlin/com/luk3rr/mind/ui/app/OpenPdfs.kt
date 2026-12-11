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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.putJsonArray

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
    /** Where the PDF was left in an earlier run, until its document answers again. */
    internal var left = LeftAt()

    /** `null` until the PDF is shown for the first time. */
    var session: PdfSession? by mutableStateOf(null)

    /** The session once its document answered. */
    private val read: ReaderModel? get() = session?.model?.takeIf { it.info != null }

    val title: String get() = read?.info?.title ?: firstTitle
    val page: Int? get() = read?.page ?: left.page
    val total: Int? get() = read?.total ?: left.total

    /** The chosen zoom; `null` fits the width. */
    val zoom: Float? get() = read.let { if (it != null) it.zoom else left.zoom }
    val continuous: Boolean? get() = read?.continuous ?: left.continuous
}

/** The place of a PDF in the document, as it is remembered between runs. */
data class LeftAt(
    val page: Int? = null,
    val total: Int? = null,
    val zoom: Float? = null,
    val continuous: Boolean? = null,
)

/**
 * The PDFs the person has open, from books and materials alike, and which one is on screen. Only the one on screen is
 * drawn: the others keep their state, not their pages.
 */
class OpenPdfs {
    val tabs = mutableStateListOf<OpenPdf>()

    /** Whether the picker of another PDF was asked for. */
    var picking by mutableStateOf(false)

    /** The PDFs last shown on this device, most recent first, closed ones included. */
    val recent = mutableStateListOf<PdfKey>()

    /** The tab last shown, which stays chosen while the reader is out of sight. */
    var current: OpenPdf? by mutableStateOf(null)
        private set

    private var showing by mutableStateOf(false)

    /** The reading mode of the reader inside the app, which ends when the reader goes out of sight. */
    val view = ReadingView()

    /** The PDF the reader is showing; `null` while the app shows its own screens. */
    val visible: OpenPdf? get() = current.takeIf { showing }

    fun find(key: PdfKey): OpenPdf? = tabs.firstOrNull { it.key == key }

    /** The tab of [key], added at the end when it is not open yet. */
    fun tab(key: PdfKey, origin: String, title: String): OpenPdf =
        find(key) ?: OpenPdf(key, origin, title).also(tabs::add)

    fun show(pdf: OpenPdf) {
        if (pdf !== current) view.hideControls()
        current = pdf
        showing = true
        if (recent.firstOrNull() != pdf.key) {
            recent.remove(pdf.key)
            recent.add(0, pdf.key)
            if (recent.size > RECENT_KEPT) recent.removeAt(recent.lastIndex)
        }
    }

    fun hide() {
        view.leave()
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
        if (current == null) hide()
        return current.takeIf { shown }
    }

    /** The tab [by] places after the current one, going round. */
    fun after(by: Int): OpenPdf? {
        if (tabs.isEmpty()) return null
        val at = tabs.indexOf(current).coerceAtLeast(0)
        return tabs[(at + by).mod(tabs.size)]
    }

    /** The list as it is remembered on this device; the documents themselves are not part of it. */
    fun encode(): String = buildJsonObject {
        current?.let { put(CURRENT, JsonPrimitive(tabs.indexOf(it))) }
        putJsonArray(TABS) { tabs.forEach { add(encodeTab(it)) } }
        putJsonArray(RECENT) { recent.forEach { add(JsonObject(encodeKey(it))) } }
    }.toString()

    /** Brings back a list that [encode] wrote, with nothing on screen; text it cannot read gives an empty list. */
    fun restore(text: String) {
        clear()
        val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return
        val saved = root[TABS] as? JsonArray ?: return
        saved.forEach { element -> (element as? JsonObject)?.let(::decodeTab)?.let(tabs::add) }
        current = (root[CURRENT] as? JsonPrimitive)?.intOrNull?.let(tabs::getOrNull)
        (root[RECENT] as? JsonArray)?.forEach { element ->
            (element as? JsonObject)?.let(::decodeKey)?.let(recent::add)
        }
    }

    fun clear() {
        tabs.clear()
        recent.clear()
        picking = false
        current = null
        hide()
    }
}

/** Whether the reader on screen is in the reading mode, with nothing of the app around it. */
internal val AppModel.readsBare: Boolean get() = pdfs.visible != null && pdfs.view.reading

private const val CURRENT = "current"
private const val TABS = "tabs"
private const val RECENT = "recent"
private const val RECENT_KEPT = 20

private fun encodeKey(key: PdfKey): Map<String, JsonPrimitive> = when (key) {
    is PdfKey.Book -> mapOf("book" to JsonPrimitive(key.uid))

    is PdfKey.Material ->
        mapOf("workspace" to JsonPrimitive(key.workspaceId), "material" to JsonPrimitive(key.materialId))
}

private fun decodeKey(saved: JsonObject): PdfKey? {
    fun value(name: String) = saved[name] as? JsonPrimitive
    val book = value("book")?.content
    val workspace = value("workspace")?.intOrNull
    val material = value("material")?.intOrNull
    return when {
        book != null -> PdfKey.Book(book)
        workspace != null && material != null -> PdfKey.Material(workspace, material)
        else -> null
    }
}

private fun encodeTab(pdf: OpenPdf): JsonObject = buildJsonObject {
    encodeKey(pdf.key).forEach { (name, value) -> put(name, value) }
    put("origin", JsonPrimitive(pdf.origin))
    put("title", JsonPrimitive(pdf.title))
    pdf.page?.let { put("page", JsonPrimitive(it)) }
    pdf.total?.let { put("total", JsonPrimitive(it)) }
    pdf.zoom?.let { put("zoom", JsonPrimitive(it)) }
    pdf.continuous?.let { put("continuous", JsonPrimitive(it)) }
}

private fun decodeTab(saved: JsonObject): OpenPdf? {
    fun value(name: String) = saved[name] as? JsonPrimitive
    val key = decodeKey(saved) ?: return null
    val pdf = OpenPdf(key, value("origin")?.content.orEmpty(), value("title")?.content.orEmpty())
    pdf.left = LeftAt(
        value("page")?.intOrNull,
        value("total")?.intOrNull,
        value("zoom")?.floatOrNull,
        value("continuous")?.booleanOrNull,
    )
    return pdf
}
