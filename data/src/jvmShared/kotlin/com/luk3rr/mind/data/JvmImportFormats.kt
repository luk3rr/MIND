/*
 * Filename: JvmImportFormats.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.importing.ImportFormats
import com.luk3rr.mind.core.importing.SheetToWrite
import com.luk3rr.mind.core.importing.ZipArchive
import com.luk3rr.mind.core.importing.ZipFileInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** The zip archives and `.xlsx` files of the import, over the JVM; the XML is read by hand (Android has no StAX). */
internal object JvmImportFormats : ImportFormats {
    override fun openZip(bytes: ByteArray): ZipArchive? = try {
        FileZip(bytes)
    } catch (_: java.io.IOException) {
        null
    } catch (_: java.util.zip.ZipException) {
        null
    }

    override fun readXlsx(bytes: ByteArray): List<List<String>> = FileZip(bytes).use { XlsxReader(it).rows() }

    override fun writeXlsx(sheets: List<SheetToWrite>): ByteArray = XlsxWriter.write(sheets)
}

/** A zip read through its central directory; the bytes wait in a temporary file until the archive is closed. */
internal class FileZip(bytes: ByteArray) : ZipArchive {
    private val file: File = Files.createTempFile("mind-zip-", ".zip").toFile()
    private val zip: ZipFile

    init {
        file.writeBytes(bytes)
        zip = try {
            ZipFile(file)
        } catch (failure: java.io.IOException) {
            file.delete()
            throw failure
        }
    }

    override val files: List<ZipFileInfo> =
        zip.entries().asSequence().filter { !it.isDirectory }.map { ZipFileInfo(it.name, it.size) }.toList()

    override fun read(name: String, limit: Long): ByteArray? {
        val entry = zip.getEntry(name) ?: return null
        zip.getInputStream(entry).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                // The real size is counted, so a header that lies about it cannot fill the memory.
                if (total > limit) return null
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }

    override fun close() {
        zip.close()
        file.delete()
    }

    private companion object {
        const val BUFFER = 8192
    }
}

private fun xmlEscape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

private fun columnLetter(index: Int): String {
    var n = index + 1
    val out = StringBuilder()
    while (n > 0) {
        val rest = (n - 1) % LETTERS
        out.insert(0, 'A' + rest)
        n = (n - 1) / LETTERS
    }
    return out.toString()
}

private const val LETTERS = 26

/** Writes the sheets of a template: text cells only, the first row of each sheet in bold. */
internal object XlsxWriter {
    @Suppress("LongMethod")
    fun write(sheets: List<SheetToWrite>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun part(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.encodeToByteArray())
                zip.closeEntry()
            }
            val overrides = sheets.indices.joinToString("") {
                "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" " +
                    "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            }
            part(
                "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                    "<Default Extension=\"rels\" " +
                    "ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/xl/workbook.xml\" " +
                    "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                    "<Override PartName=\"/xl/styles.xml\" " +
                    "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                    overrides + "</Types>",
            )
            part(
                "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" " +
                    "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" " +
                    "Target=\"xl/workbook.xml\"/></Relationships>",
            )
            part(
                "xl/workbook.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                    "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
                    sheets.mapIndexed { i, sheet ->
                        "<sheet name=\"${xmlEscape(sheet.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>"
                    }.joinToString("") + "</sheets></workbook>",
            )
            part(
                "xl/_rels/workbook.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    sheets.indices.joinToString("") {
                        "<Relationship Id=\"rId${it + 1}\" " +
                            "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" " +
                            "Target=\"worksheets/sheet${it + 1}.xml\"/>"
                    } +
                    "<Relationship Id=\"rId${sheets.size + 1}\" " +
                    "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" " +
                    "Target=\"styles.xml\"/></Relationships>",
            )
            part(
                "xl/styles.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                    "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
                    "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
                    "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill>" +
                    "<fill><patternFill patternType=\"gray125\"/></fill></fills>" +
                    "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
                    "<cellStyleXfs count=\"1\">" +
                    "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                    "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
                    "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" " +
                    "applyFont=\"1\"/></cellXfs>" +
                    "</styleSheet>",
            )
            sheets.forEachIndexed { i, sheet -> part("xl/worksheets/sheet${i + 1}.xml", sheetXml(sheet)) }
        }
        return out.toByteArray()
    }

    private fun sheetXml(sheet: SheetToWrite): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        append("<cols>")
        sheet.widths.forEachIndexed { i, width ->
            append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$width\" customWidth=\"1\"/>")
        }
        append("</cols><sheetData>")
        sheet.rows.forEachIndexed { r, row ->
            append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, value ->
                if (value.isNotEmpty()) {
                    append("<c r=\"${columnLetter(c)}${r + 1}\" t=\"inlineStr\"")
                    if (r == 0) append(" s=\"1\"")
                    append("><is><t xml:space=\"preserve\">${xmlEscape(value)}</t></is></c>")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }
}
