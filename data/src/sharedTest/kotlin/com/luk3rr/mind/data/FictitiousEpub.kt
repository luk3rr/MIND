/*
 * Filename: FictitiousEpub.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal const val BOOK_TITLE = "The Invented Lighthouse"
internal const val BOOK_AUTHOR = "Ada Nobody"

private const val CONTAINER = """<?xml version="1.0"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>
<rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""

/** A chapter of made-up sentences, each paragraph numbered so that a page can be told from another. */
internal fun chapterText(chapter: Int, paragraphs: Int): String = (1..paragraphs).joinToString("") {
    "<p>Paragraph $it of part $chapter: the patient keeper counts uninterrupted waves beside the " +
        "extraordinarily quiet harbour, café and ação included.</p>"
}

private fun page(body: String) = """<?xml version="1.0" encoding="utf-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>part</title></head><body>$body</body></html>"""

private fun packageOf(chapters: Int): String {
    val items = (1..chapters).joinToString("") {
        """<item id="c$it" href="c$it.xhtml" media-type="application/xhtml+xml"/>"""
    }
    val spine = (1..chapters).joinToString("") { """<itemref idref="c$it"/>""" }
    return """<?xml version="1.0"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="id">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$BOOK_TITLE</dc:title>
<dc:creator>$BOOK_AUTHOR</dc:creator><dc:identifier id="id">fictitious</dc:identifier></metadata>
<manifest><item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>$items</manifest>
<spine toc="ncx">$spine</spine></package>"""
}

private fun contentsOf(chapters: Int): String {
    val points = (1..chapters).joinToString("") {
        """<navPoint id="n$it" playOrder="$it"><navLabel><text>Part $it</text></navLabel>""" +
            """<content src="c$it.xhtml"/></navPoint>"""
    }
    return """<?xml version="1.0"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><navMap>$points</navMap></ncx>"""
}

/**
 * Writes an EPUB of invented text. [before] goes at the start of every chapter and [extra] adds or replaces entries,
 * to make books that should not be trusted.
 */
internal fun fictitiousEpub(
    file: File,
    chapters: Int = 3,
    paragraphs: Int = 40,
    before: String = "",
    extra: Map<String, ByteArray> = emptyMap(),
): File {
    val entries = linkedMapOf(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to CONTAINER,
        "OEBPS/content.opf" to packageOf(chapters),
        "OEBPS/toc.ncx" to contentsOf(chapters),
    )
    for (chapter in 1..chapters) {
        entries["OEBPS/c$chapter.xhtml"] = page("$before<h1>Part $chapter</h1>${chapterText(chapter, paragraphs)}")
    }
    ZipOutputStream(file.outputStream()).use { zip ->
        (entries.mapValues { it.value.encodeToByteArray() } + extra).forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return file
}
