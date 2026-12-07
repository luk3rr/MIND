/*
 * Filename: SyntheticPdf.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.random.Random

private const val CHUNK = 1 shl 20

/** An output stream that knows how many bytes went through it, so the table of offsets of a PDF can be written. */
private class Counting(private val out: OutputStream) : OutputStream() {
    var count = 0L
        private set

    override fun write(byte: Int) {
        out.write(byte)
        count += 1
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        out.write(bytes, offset, length)
        count += length
    }

    override fun flush() = out.flush()

    override fun close() = out.close()
}

private fun escaped(text: String) = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

/**
 * Writes a PDF with [pages] pages of one line of text each, an optional `Info.Title` and an object of [junkMegabytes]
 * of bytes nothing points to, streamed so that the generator never holds the file in memory. The file is as large as
 * a scanned book while PDFBox only needs the end of it to open it.
 */
fun writeSyntheticPdf(
    file: File,
    pages: Int = 3,
    junkMegabytes: Int = 0,
    title: String? = null,
    author: String? = null,
) {
    val offsets = mutableListOf<Long>()
    Counting(BufferedOutputStream(file.outputStream(), CHUNK)).use { out ->
        fun text(value: String) = out.write(value.toByteArray(Charsets.ISO_8859_1))

        fun obj(number: Int, body: () -> Unit) {
            offsets += out.count
            text("$number 0 obj\n")
            body()
            text("\nendobj\n")
        }

        val first = 5
        text("%PDF-1.7\n")
        obj(1) { text("<< /Type /Catalog /Pages 2 0 R >>") }
        obj(2) {
            text(
                "<< /Type /Pages /Count $pages /Kids [${(0 until pages).joinToString(" ") {
                    "${first + it} 0 R"
                }}] >>",
            )
        }
        obj(3) { text("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>") }
        val fields = listOfNotNull(title?.let { "/Title (${escaped(it)})" }, author?.let { "/Author (${escaped(it)})" })
        val info = "<< ${fields.joinToString(" ")} >>"
        obj(4) { text(info) }
        repeat(pages) { index ->
            obj(first + index) {
                val content = first + pages + index
                text(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] " +
                        "/Resources << /Font << /F1 3 0 R >> >> /Contents $content 0 R >>",
                )
            }
        }
        repeat(pages) { index ->
            obj(first + pages + index) {
                val draw = "BT /F1 18 Tf 72 700 Td (Page ${index + 1}) Tj ET"
                text("<< /Length ${draw.length} >>\nstream\n$draw\nendstream")
            }
        }
        val junk = first + 2 * pages
        if (junkMegabytes > 0) {
            obj(junk) {
                val chunk = Random(1).nextBytes(CHUNK)
                text("<< /Length ${junkMegabytes.toLong() * CHUNK} >>\nstream\n")
                repeat(junkMegabytes) { out.write(chunk, 0, chunk.size) }
                text("\nendstream")
            }
        }
        val size = offsets.size + 1
        val table = out.count
        text("xref\n0 $size\n0000000000 65535 f \n")
        offsets.forEach { text("%010d 00000 n \n".format(it)) }
        text("trailer\n<< /Size $size /Root 1 0 R /Info 4 0 R >>\nstartxref\n$table\n%%EOF\n")
    }
}
