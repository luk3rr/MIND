/*
 * Filename: PdfiumDocumentsTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.reader.Glyph
import com.luk3rr.mind.core.reader.PixelArea
import kotlinx.coroutines.runBlocking
import org.junit.After
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val WIDTH = 612
private const val HEIGHT = 792

/** A file of this size would not fit the memory of an app if it were read whole. */
private const val HUGE = 700L * 1024 * 1024

/** A one page PDF encrypted with a password (made with `qpdf --encrypt`). */
private val LOCKED = listOf(
    "JVBERi0xLjcKJb/3ov4KMSAwIG9iago8PCAvRXh0ZW5zaW9ucyA8PCAvQURCRSA8PCAvQmFzZVZlcnNpb24gLzEuNyAvRXh0ZW5z",
    "aW9uTGV2ZWwgOCA+PiA+PiAvUGFnZXMgMiAwIFIgL1R5cGUgL0NhdGFsb2cgPj4KZW5kb2JqCjIgMCBvYmoKPDwgL0NvdW50IDEg",
    "L0tpZHMgWyAzIDAgUiBdIC9UeXBlIC9QYWdlcyA+PgplbmRvYmoKMyAwIG9iago8PCAvTWVkaWFCb3ggWyAwIDAgMTAwIDEwMCBd",
    "IC9QYXJlbnQgMiAwIFIgL1Jlc291cmNlcyA8PCA+PiAvVHlwZSAvUGFnZSA+PgplbmRvYmoKNCAwIG9iago8PCAvQ0YgPDwgL1N0",
    "ZENGIDw8IC9BdXRoRXZlbnQgL0RvY09wZW4gL0NGTSAvQUVTVjMgL0xlbmd0aCAzMiA+PiA+PiAvRmlsdGVyIC9TdGFuZGFyZCAv",
    "TGVuZ3RoIDI1NiAvTyA8M2M0YTczNDhlZDQ1YTExMDY3OWZhMGI0NGQwMjg3NWJjMzM5ZDYyMDhkNjRlNWEwNDI2ZjMzYmQyODNm",
    "MWE3NDA3ZTdjNWRjMDVlMjBlOGIzMTM4ZTQ0NDNkMDZkMmE3PiAvT0UgPDM5MDlkYzYxNmViOWI5N2RkNmQ4NmE5ODc2NTIwNjFh",
    "NjhlYjA3NjY5MmU1ODE1YjE1ZTY4N2M5ODk3MDViYzI+IC9QIC00IC9QZXJtcyA8Mzg4NGY4OTFjODQ3NmYzZmU4OTcyY2RiMmI4",
    "Nzc1Y2E+IC9SIDYgL1N0bUYgL1N0ZENGIC9TdHJGIC9TdGRDRiAvVSA8YTAxNmJkYTcyNDhkYWU1YjZiNTAyMTQwNDUwMWVkN2Nl",
    "ZjA1ZDhhYjJjYjRkZTYxZTBiMjliOWMwZGQwOTY3ZmI1NDUyMGJhNjhiYzViYTIwY2EzOWUwZGJiZmJhMjZmPiAvVUUgPGRiYjQ3",
    "ZTYyMDI3MGIyODc5OGI3MTVjNGYzOThhYWQ5NTUwNzQyMWVhYzZmNTI5YTg5ZTc4ZjU5ZWI1ZThmOGQ+IC9WIDUgPj4KZW5kb2Jq",
    "CnhyZWYKMCA1CjAwMDAwMDAwMDAgNjU1MzUgZiAKMDAwMDAwMDAxNSAwMDAwMCBuIAowMDAwMDAwMTMwIDAwMDAwIG4gCjAwMDAw",
    "MDAxODkgMDAwMDAgbiAKMDAwMDAwMDI3OSAwMDAwMCBuIAp0cmFpbGVyIDw8IC9Sb290IDEgMCBSIC9JRCBbPGM1ZTQ1Y2VlYjkx",
    "YmYzZGI1YWI0NDhhYjJhYmQ0NTMwPjxjNWU0NWNlZWI5MWJmM2RiNWFiNDQ4YWIyYWJkNDUzMD5dIC9FbmNyeXB0IDQgMCBSID4+",
    "CnN0YXJ0eHJlZgo4MjYKJSVFT0YK",
).joinToString("")

/** One page of text: where it starts, in the coordinates of the PDF, and how it is turned and cut. */
private class Page(val lines: List<String>, val rotate: Int = 0, val cropBox: String? = null)

/** A PDF written by hand: Helvetica text, an outline of two levels and nothing else. */
private fun pdf(file: File, pages: List<Page>, outline: Boolean = true, padding: Long = 0): File {
    val bodies = mutableListOf<String>()
    fun add(body: String): Int {
        bodies += body
        return bodies.size
    }
    add("") // 1: the catalog, filled at the end
    add("") // 2: the page tree
    val font = add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
    val kids = pages.map { page ->
        val text = page.lines.mapIndexed { at, line ->
            "BT /F1 24 Tf 72 ${700 - at * 40} Td ($line) Tj ET"
        }.joinToString("\n")
        val content = add("<< /Length ${text.length} >>\nstream\n$text\nendstream")
        val crop = page.cropBox?.let { "/CropBox [$it]" }.orEmpty()
        add(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $WIDTH $HEIGHT] $crop /Rotate ${page.rotate} " +
                "/Resources << /Font << /F1 $font 0 R >> >> /Contents $content 0 R >>",
        )
    }
    var outlines = ""
    if (outline) {
        val root = bodies.size + 1
        outlines = "/Outlines $root 0 R"
        add("<< /Type /Outlines /First ${root + 1} 0 R /Last ${root + 1} 0 R /Count 2 >>")
        add(
            "<< /Title (Chapter) /Parent $root 0 R /First ${root + 2} 0 R /Last ${root + 2} 0 R /Count 1 " +
                "/Dest [${kids.first()} 0 R /Fit] >>",
        )
        add("<< /Title (Section) /Parent ${root + 1} 0 R /Dest [${kids.last()} 0 R /Fit] >>")
    }
    bodies[0] = "<< /Type /Catalog /Pages 2 0 R $outlines >>"
    bodies[1] = "<< /Type /Pages /Count ${kids.size} /Kids [${kids.joinToString(" ") { "$it 0 R" }}] >>"

    // The padding is a hole between the objects and the cross-reference table, which the reader jumps over.
    RandomAccessFile(file, "rw").use { out ->
        out.setLength(0)
        out.writeBytes("%PDF-1.7\n")
        val offsets = bodies.mapIndexed { at, body ->
            out.filePointer.also { out.writeBytes("${at + 1} 0 obj\n$body\nendobj\n") }
        }
        out.seek(out.filePointer + padding)
        val table = out.filePointer
        out.writeBytes("\nxref\n0 ${bodies.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { out.writeBytes("%010d 00000 n \n".format(it)) }
        out.writeBytes("trailer\n<< /Size ${bodies.size + 1} /Root 1 0 R >>\nstartxref\n${table + 1}\n%%EOF\n")
    }
    return file
}

private fun List<Glyph>.text() = joinToString("") { it.ch }

class PdfiumDocumentsTest {
    private val folder = File(
        InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
        "pdfium-test",
    ).also { it.mkdirs() }
    private val documents = PdfiumDocuments()

    private fun file(name: String) = File(folder, name)

    @After
    fun clean() {
        documents.close()
        folder.deleteRecursively()
    }

    @Test
    fun givesSizesOutlineAndTextInReadingOrder() = runBlocking {
        val path = pdf(file("a.pdf"), listOf(Page(listOf("Hello graphs", "second line")), Page(listOf("end")))).path

        assertEquals(listOf(612.0, 612.0), documents.pageSizes(path).map { it.width })
        assertEquals(
            listOf(OutlineEntry("Chapter", 1, 0), OutlineEntry("Section", 2, 1)),
            documents.outline(path),
        )
        val glyphs = documents.glyphs(path, 1)
        assertEquals("Hello graphs second line ", glyphs.text())
        assertEquals(listOf(1, 2), glyphs.map { it.line }.distinct())

        val first = checkNotNull(glyphs.first().box)
        // The baseline is 700 points above the bottom, so the capital ends there and starts above it.
        assertTrue(first.x in 72.0..77.0, "left ${first.x}")
        assertTrue(first.y + first.height in 90.0..94.0 && first.height in 12.0..24.0, "top ${first.y} ${first.height}")
        val second = checkNotNull(glyphs.last { it.box != null }.box)
        assertTrue(second.y > first.y + first.height)
    }

    @Test
    fun boxesFollowThePageAsItIsSeen() = runBlocking {
        val path = pdf(
            file("turned.pdf"),
            listOf(Page(listOf("Turned"), rotate = 90), Page(listOf("Cut"), cropBox = "36 36 576 756")),
        ).path

        val sizes = documents.pageSizes(path)
        assertEquals(792.0 to 612.0, sizes[0].width to sizes[0].height)
        assertEquals(540.0 to 720.0, sizes[1].width to sizes[1].height)

        // Turned a quarter to the right, a line that ran to the right now runs down.
        val turned = documents.glyphs(path, 1).mapNotNull { it.box }
        assertTrue(turned.last().y > turned.first().y + 40)
        assertTrue(turned.all { it.x in 690.0..730.0 }, "x ${turned.map { it.x }}")

        val cut = checkNotNull(documents.glyphs(path, 2).first().box)
        assertTrue(cut.x in 36.0..41.0 && cut.y + cut.height in 54.0..58.0, "${cut.x} ${cut.y} ${cut.height}")
    }

    @Test
    fun drawsAPageAndAnAreaOfIt() = runBlocking {
        val path = pdf(file("draw.pdf"), listOf(Page(listOf("MMMMMMMM")))).path
        val box = checkNotNull(documents.glyphs(path, 1).first().box)

        val whole = documents.draw(path, 1, 2.0)
        assertEquals(1224 to 1584, whole.width to whole.height)

        val area = PixelArea((box.x * 2).toInt(), (box.y * 2).toInt(), 200, (box.height * 2).toInt() + 1)
        val cut = documents.draw(path, 1, 2.0, area)
        val bitmap = BitmapFactory.decodeByteArray(cut.png, 0, cut.png.size)
        assertEquals(area.width to area.height, bitmap.width to bitmap.height)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue(pixels.any { Color.red(it) < 80 }, "the letters are inside the area their box gives")
        assertTrue(pixels.any { it == Color.WHITE })
    }

    @Test
    fun refusesWhatIsNotAPdfAndForgetsAFileItReleased() = runBlocking {
        val broken = file("broken.pdf").also { it.writeText("not a pdf") }

        val refused = assertFailsWith<ExtractionException> { documents.pageSizes(broken.path) }
        assertEquals(ErrorCode.EXTRACTION_FAILED, refused.code)

        val path = pdf(file("b.pdf"), listOf(Page(listOf("kept"))), outline = false).path
        assertEquals(emptyList(), documents.outline(path))
        assertEquals(1, documents.openCount)
        documents.release(path)
        assertEquals(0, documents.openCount)
    }

    @Test
    fun saysWhenThePdfAsksForAPassword() = runBlocking {
        val locked = file("locked.pdf").also { it.writeBytes(Base64.decode(LOCKED, Base64.DEFAULT)) }

        val refused = assertFailsWith<ExtractionException> { documents.pageSizes(locked.path) }
        assertEquals(ErrorCode.PDF_PROTECTED, refused.code)
    }

    @Test
    fun readsAFileLargerThanTheMemoryOfTheApp() = runBlocking {
        val large = pdf(file("large.pdf"), listOf(Page(listOf("first")), Page(listOf("last"))), padding = HUGE)
        assertTrue(large.length() > HUGE)
        assertTrue(Runtime.getRuntime().maxMemory() < HUGE)

        assertEquals(2, documents.pageSizes(large.path).size)
        assertEquals("last ", documents.glyphs(large.path, 2).text())
        assertTrue(documents.draw(large.path, 2, 1.0).png.isNotEmpty())
    }
}
