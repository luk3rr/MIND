/*
 * Filename: DocxReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions") // one small function per part of the package

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.ingestion.Block
import com.luk3rr.mind.core.ingestion.Extraction
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.ingestion.blocksToSegments
import com.luk3rr.mind.core.ingestion.rowText
import com.luk3rr.mind.core.ingestion.squeeze
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.SAXException
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

private const val CORRUPTED = "O arquivo Word está corrompido ou não pôde ser aberto."
private const val EMPTY = "O documento Word não tem texto."
private const val MAX_PART_BYTES = 64 * 1024 * 1024
private const val NON_BREAKING_HYPHEN = "‑"
private const val SOFT_HYPHEN = "­"
private val HEADING_STYLE = Regex("heading ([1-6])", RegexOption.IGNORE_CASE)
private val PARTS = setOf("word/document.xml", "word/styles.xml", "word/footnotes.xml", "word/endnotes.xml")

private fun corrupted(): Nothing = throw ExtractionException(ErrorCode.EXTRACTION_FAILED, CORRUPTED)

private fun refuse(cause: Exception): Nothing =
    throw ExtractionException(ErrorCode.EXTRACTION_FAILED, CORRUPTED).apply { initCause(cause) }

/** The XML parts of the package that are read. */
private fun partsOf(bytes: ByteArray): Map<String, ByteArray> {
    val parts = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        generateSequence { zip.nextEntry }.filter { it.name in PARTS }.forEach { entry ->
            val data = zip.readNBytesUpTo(MAX_PART_BYTES + 1)
            if (data.size > MAX_PART_BYTES) corrupted()
            parts[entry.name] = data
        }
    }
    return parts
}

private fun java.io.InputStream.readNBytesUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** The root of a part. A document type is refused: Word writes none, and it is how XML reaches outside. */
private fun root(data: ByteArray): Element {
    if ("<!DOCTYPE" in data.decodeToString()) corrupted()
    val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
    return factory.newDocumentBuilder().parse(ByteArrayInputStream(data)).documentElement
}

private fun Element.elements(): List<Element> =
    generateSequence(firstChild) { it.nextSibling }.filter { it.nodeType == Node.ELEMENT_NODE }
        .map { it as Element }.toList()

private fun Element.child(name: String): Element? = elements().firstOrNull { it.localName == name }

/** An attribute of the Word namespace, whatever prefix the file gives it. */
private fun Element.word(name: String): String? = (0 until attributes.length)
    .map { attributes.item(it) }
    .firstOrNull { (it.localName ?: it.nodeName) == name }
    ?.nodeValue

/** The ids of the paragraph styles that are headings, with their level. */
private fun headingStyles(styles: Element?): Map<String, Int> = styles?.elements().orEmpty()
    .filter { it.localName == "style" }
    .mapNotNull { style ->
        val id = style.word("styleId") ?: return@mapNotNull null
        val name = style.child("name")?.word("val").orEmpty()
        HEADING_STYLE.matchEntire(name)?.let { id to it.groupValues[1].toInt() }
    }
    .toMap()

/** Reads the body of a document into blocks, in reading order. */
private class Body(private val headings: Map<String, Int>, private val notes: Map<String, Element>) {
    private val blocks = mutableListOf<Block>()
    private val cited = mutableListOf<Element>()

    fun read(body: Element): List<Block> {
        container(body)
        // The footnotes and endnotes come after the text, each with the mark that leads back to it.
        cited.toList().forEach { note ->
            val text = squeeze(note.elements().joinToString(" ") { textOf(it, mutableListOf()) })
            blocks += Block.Text(squeeze("$text ↑"))
        }
        return blocks
    }

    private fun container(element: Element) {
        for (child in element.elements()) {
            when (child.localName) {
                "p" -> paragraph(child)
                "tbl" -> table(child)
                "sdtPr", "del", "moveFrom" -> Unit
                else -> container(child)
            }
        }
    }

    private fun paragraph(element: Element) {
        val boxes = mutableListOf<Element>()
        val text = squeeze(textOf(element, boxes))
        val level = headings[element.child("pPr")?.child("pStyle")?.word("val")]
        if (text.isNotEmpty()) blocks += if (level != null) Block.Heading(level, text) else Block.Text(text)
        boxes.forEach(::container)
    }

    /** The text of the runs under [element]; the text boxes found on the way are left in [boxes]. */
    private fun textOf(element: Element, boxes: MutableList<Element>): String = buildString {
        for (child in element.elements()) {
            when (child.localName) {
                "t" -> append(child.textContent)

                // A line break separates words, so it is a space.
                "tab", "br", "cr" -> append(' ')

                "noBreakHyphen" -> append(NON_BREAKING_HYPHEN)

                "softHyphen" -> append(SOFT_HYPHEN)

                "footnoteReference" -> append(cite("footnote", child))

                "endnoteReference" -> append(cite("endnote", child))

                "pPr", "rPr", "del", "moveFrom", "instrText", "delText", "Choice" -> Unit

                "txbxContent" -> boxes += child

                "p" -> append(' ').append(textOf(child, boxes))

                else -> append(textOf(child, boxes))
            }
        }
    }

    private fun cite(kind: String, reference: Element): String {
        val note = notes["$kind:${reference.word("id")}"] ?: return ""
        cited += note
        return "[${cited.size}]"
    }

    private fun table(element: Element) {
        for (child in element.elements()) {
            when (child.localName) {
                "tr" -> row(child)
                "tblPr", "tblGrid" -> Unit
                else -> table(child)
            }
        }
    }

    private fun row(element: Element) {
        val boxes = mutableListOf<Element>()
        val cells = cellsOf(element)
            // A cell that continues a vertical merge is part of the one above.
            .filterNot { cell ->
                val merge = cell.child("tcPr")?.child("vMerge")
                merge != null && merge.word("val") != "restart"
            }
            .map { squeeze(textOf(it, boxes)) }
        rowText(cells)?.let { blocks += Block.Text(it) }
        boxes.forEach(::container)
    }

    private fun cellsOf(element: Element): List<Element> = element.elements().flatMap {
        when (it.localName) {
            "tc" -> listOf(it)
            "trPr", "del" -> emptyList()
            else -> cellsOf(it)
        }
    }
}

private fun notesOf(kind: String, part: Element?): List<Pair<String, Element>> = part?.elements().orEmpty()
    .filter { it.localName == kind && it.word("type") == null }
    .map { "$kind:${it.word("id")}" to it }

private fun blocksOf(bytes: ByteArray): List<Block> {
    val parts = partsOf(bytes)
    val document = root(parts["word/document.xml"] ?: corrupted())
    val notes = notesOf("footnote", parts["word/footnotes.xml"]?.let(::root)) +
        notesOf("endnote", parts["word/endnotes.xml"]?.let(::root))
    val body = Body(headingStyles(parts["word/styles.xml"]?.let(::root)), notes.toMap())
    return body.read(document.child("body") ?: corrupted())
}

/** Word documents: headings become sections, tables become ` | ` separated lines. */
internal fun readDocx(bytes: ByteArray, progress: (Double, String) -> Unit): Extraction {
    val blocks = try {
        blocksOf(bytes)
    } catch (failure: IOException) {
        refuse(failure)
    } catch (failure: SAXException) {
        refuse(failure)
    }
    val segments = blocksToSegments(blocks)
    progress(1.0, "documento lido")
    if (segments.isEmpty()) throw ExtractionException(ErrorCode.EXTRACTION_FAILED, EMPTY)
    return Extraction(segments)
}
