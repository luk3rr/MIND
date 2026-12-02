/*
 * Filename: DocumentReaderTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.ingestion.ExtractionException
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

private fun docx(body: String, prolog: String = "", endnotes: String = ""): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        fun part(name: String, xml: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(xml.encodeToByteArray())
        }
        part("word/document.xml", "$prolog<w:document xmlns:w=\"$WORD\"><w:body>$body</w:body></w:document>")
        part("word/endnotes.xml", "<w:endnotes xmlns:w=\"$WORD\">$endnotes</w:endnotes>")
    }
    return out.toByteArray()
}

private fun p(vararg runs: String) = "<w:p>${runs.joinToString("") { "<w:r>$it</w:r>" }}</w:p>"

private fun t(text: String) = "<w:t>$text</w:t>"

private fun textsOf(bytes: ByteArray) = readDocx(bytes) { _, _ -> }.segments.map { it.text }

class DocumentReaderTest {
    @Test
    fun breaksSeparateWordsAndSpecialHyphensStay() {
        val body = p(t("um"), "<w:br/>", t("dois"), "<w:noBreakHyphen/>", t("três"), "<w:softHyphen/>", t("x"))
        assertEquals(listOf("um dois‑três­x"), textsOf(docx(body)))
    }

    @Test
    fun cellsKeepTheirParagraphsApartAndTextBoxesAndEndnotesFollow() {
        fun cell(content: String, properties: String = "") = "<w:tc><w:tcPr>$properties</w:tcPr>$content</w:tc>"
        val table = "<w:tbl><w:tr>${cell(p(t("a")) + p(t("b")))}${cell(p(t("c")), "<w:vMerge w:val=\"restart\"/>")}" +
            "</w:tr><w:tr>${cell(p(t("d")))}${cell(p(t("repete")), "<w:vMerge/>")}</w:tr></w:tbl>"
        val box = p("<w:pict><w:txbxContent>${p(t("na caixa"))}</w:txbxContent></w:pict>", t("fora"))
        val cited = p(t("citado"), "<w:endnoteReference w:id=\"1\"/>", "<w:endnoteReference w:id=\"9\"/>")
        val note = "<w:endnote w:id=\"1\">${p(t("a nota"))}</w:endnote>"
        assertEquals(
            listOf("a b | c\n\nd\n\nfora\n\nna caixa\n\ncitado[1]\n\na nota ↑"),
            textsOf(docx(table + box + cited, endnotes = note)),
        )
    }

    @Test
    fun aDocumentTypeIsRefused() {
        val hostile = docx(p(t("x")), "<!DOCTYPE d [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>")
        assertFailsWith<ExtractionException> { textsOf(hostile) }
    }

    @Test
    fun theDesktopReadsWordAndPdf() = runBlocking {
        val reader = desktopReader(ocr = null)
        assertTrue(reader.supports("pdf") && reader.supports("docx"))
        assertFalse(reader.supports("odt"))
        assertEquals("x", reader.extract("docx", docx(p(t("x")))) { _, _ -> }.segments.single().text)
    }
}
