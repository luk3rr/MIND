/*
 * Filename: ReaderServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.reader

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.OpenWorkspaces
import com.luk3rr.mind.core.ReaderApiImpl
import com.luk3rr.mind.core.clock.UTC
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderCropInput
import com.luk3rr.mind.core.contract.ReaderLocateInput
import com.luk3rr.mind.core.contract.ReaderPageInput
import com.luk3rr.mind.core.contract.ReaderRenderInput
import com.luk3rr.mind.core.contract.ReaderSearchInput
import com.luk3rr.mind.core.contract.ReaderTargetInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.generation.GenerationFactory
import com.luk3rr.mind.core.generation.GenerationRows
import com.luk3rr.mind.core.generation.material
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.images.MemoryFiles
import com.luk3rr.mind.core.images.png
import com.luk3rr.mind.core.ingestion.ExtractionException
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.store.StoreFactory
import com.luk3rr.mind.core.store.WorkspaceRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val A4_WIDTH = 595.0
private const val A4_HEIGHT = 842.0

/** One glyph for each character, ten points wide, on lines twelve points apart. */
private fun glyphsOf(vararg lines: String): List<Glyph> = lines.flatMapIndexed { row, text ->
    text.mapIndexed { column, ch ->
        val box = if (ch == ' ') null else PageBox(column * 10.0, row * 12.0, 10.0, 12.0)
        Glyph(ch.toString(), box, row)
    } + Glyph(" ", null, row)
}

private class FakePdf : PdfDocuments {
    var sizes = listOf(PageSize(A4_WIDTH, A4_HEIGHT), PageSize(A4_WIDTH, A4_HEIGHT))
    var text = listOf(glyphsOf("Primeira linha", "com a Função"), glyphsOf("   "))
    var broken: ExtractionException? = null
    var drawFails: Throwable? = null
    val drawn = mutableListOf<Pair<Double, PixelArea?>>()

    override suspend fun pageSizes(path: String) = broken?.let { throw it } ?: sizes

    var contents = listOf(OutlineEntry("Começo", 1, 0), OutlineEntry("Além do fim", 9, 0), OutlineEntry(" ", 2, 1))

    override suspend fun outline(path: String) = contents

    override suspend fun glyphs(path: String, page: Int) = text[page - 1]

    val recognizing = mutableListOf<Boolean>()

    override suspend fun layoutGlyphs(path: String, page: Int, recognize: Boolean): LayoutGlyphs {
        recognizing += recognize
        return LayoutGlyphs(text[page - 1], recognize)
    }

    override suspend fun draw(path: String, page: Int, scale: Double, area: PixelArea?): PageImage {
        drawFails?.let { throw it }
        drawn += scale to area
        return PageImage(png(), 2, 3)
    }
}

/** Only the accents the tests use. */
private val accents = object : TextNormalizer {
    override fun nfkc(text: String) = text

    override fun nfd(text: String) = text.replace("ç", "ç").replace("ã", "ã")
}

class ReaderServiceTest {
    private val rows = GenerationRows().apply {
        materials[1] = material(1).copy(kind = "pdf", pageCount = 2)
        materials[2] = material(2)
        materials[3] = material(3).copy(kind = "pdf")
    }
    private val pdf = FakePdf()
    private val files = MemoryFiles()
    private val memory = MemoryWorkspace()

    private suspend fun reader(documents: PdfDocuments? = pdf, writable: Boolean = true): ReaderApiImpl {
        val writes = GenerationFactory(Memory(memory), rows)
        val factory = object : StoreFactory by writes {
            override suspend fun openWorkspace(dataDir: String, folder: String): WorkspaceStore {
                val store = writes.openWorkspace(dataDir, folder)
                return object : WorkspaceStore by store {}
            }
        }
        val stores = OpenWorkspaces(factory, "/data", KnownMigrations(listOf("a0"), emptyList()))
        val row = WorkspaceRow(1, "One", "one", "2026-01-01T00:00:00.000Z")
        assertIs<Result.Ok<*>>(stores.openChecked(row, writable))
        val resolve: suspend (Int, String) -> String? = { _, stored -> stored.takeIf { !it.startsWith("files/3/") } }
        return ReaderApiImpl(
            ReaderService(
                stores,
                resolve,
                documents,
                ImageService({
                    files
                }, { 0L }),
                accents,
                { 0L },
                UTC,
            ),
        )
    }

    private fun <T> Result<T>.data() = assertIs<Result.Ok<T>>(this).data

    private fun Result<*>.code() = assertIs<Result.Fail>(this).error.code

    @Test
    fun turningThePageForwardCountsWhatWasLeftBehindForTheDay() = runTest {
        val reader = reader()
        reader.savePosition(ReaderPageInput(1, 1, 1)).data()
        assertTrue(memory.pagesRead.isEmpty())

        reader.savePosition(ReaderPageInput(1, 1, 2)).data()
        reader.savePosition(ReaderPageInput(1, 1, 1)).data()
        reader.savePosition(ReaderPageInput(1, 1, 2)).data()

        assertEquals("1-2", memory.pagesRead.values.single().toString())
    }

    @Test
    fun theLayoutOfAPageGivesTheLinesWithTheirCharacterBorders() = runTest {
        val layout = reader().layout(ReaderPageInput(1, 1, 1)).data()
        assertEquals(A4_WIDTH, layout.width)
        assertEquals(listOf("Primeira linha", "com a Função"), layout.lines.map { it.text })
        assertEquals(15, layout.lines.first().edges.size)
        assertTrue(layout.recognized)
        assertEquals(listOf(true), pdf.recognizing)
    }

    @Test
    fun aFolderThatCannotBeWrittenToDoesNotReadPictures() = runTest {
        val layout = reader(writable = false).layout(ReaderPageInput(1, 1, 1)).data()
        assertFalse(layout.recognized)
        assertEquals(listOf(false), pdf.recognizing)
    }

    @Test
    fun theLayoutOfAPageThatDoesNotExistIsRefused() = runTest {
        assertEquals(ErrorCode.VALIDATION_ERROR, reader().layout(ReaderPageInput(1, 1, 3)).code())
    }

    @Test
    fun theTableOfContentsKeepsOnlyEntriesThatPointAtAPageAndHaveAName() = runTest {
        val outline = reader().outline(ReaderTargetInput(1, 1))
        assertEquals(listOf(OutlineEntry("Começo", 1, 0)), (outline as Result.Ok).data.entries)
    }

    @Test
    fun onlyAReadablePdfOfTheWorkspaceIsOpened() = runTest {
        val reader = reader()
        assertTrue(reader.available)
        assertEquals(2, reader.info(ReaderTargetInput(1, 1)).data().pageCount)
        assertEquals(ErrorCode.UNSUPPORTED_FILE, reader.info(ReaderTargetInput(1, 2)).code())
        assertEquals(ErrorCode.FILE_MISSING, reader.info(ReaderTargetInput(1, 3)).code())
        assertEquals(ErrorCode.MATERIAL_NOT_FOUND, reader.info(ReaderTargetInput(1, 9)).code())
        assertEquals(ErrorCode.VALIDATION_ERROR, reader.text(ReaderPageInput(1, 1, 3)).code())
        pdf.broken = ExtractionException(ErrorCode.PDF_PROTECTED, "senha")
        assertEquals(ErrorCode.PDF_PROTECTED, reader.info(ReaderTargetInput(1, 1)).code())
        val none = reader(documents = null)
        assertFalse(none.available)
        assertEquals(ErrorCode.UNSUPPORTED_FILE, none.info(ReaderTargetInput(1, 1)).code())
    }

    @Test
    fun theLinesAndTheOccurrencesComeWithTheirBoxes() = runTest {
        val reader = reader()
        val lines = reader.text(ReaderPageInput(1, 1, 1)).data().lines
        assertEquals(listOf("Primeira linha", "com a Função"), lines.map { it.text })
        assertEquals(140.0, lines.first().width)
        assertEquals(emptyList(), reader.text(ReaderPageInput(1, 1, 2)).data().lines)
        val found = reader.search(ReaderSearchInput(1, 1, "FUNCAO")).data()
        assertFalse(found.truncated)
        assertEquals(listOf(PageBox(60.0, 12.0, 60.0, 12.0)), found.hits.single().rects)
        assertEquals(2, reader.search(ReaderSearchInput(1, 1, " linha \n com ")).data().hits.single().rects.size)
        assertEquals(emptyList(), reader.search(ReaderSearchInput(1, 1, "  ")).data().hits)
    }

    @Test
    fun aSearchKeepsAtMostSoManyOccurrences() = runTest {
        pdf.text = listOf(glyphsOf("a".repeat(MAX_FOUND + 1)), glyphsOf("a"))
        val found = reader().search(ReaderSearchInput(1, 1, "a")).data()
        assertEquals(MAX_FOUND, found.hits.size)
        assertTrue(found.truncated)
    }

    @Test
    fun aQuoteIsFoundWholeOrByItsFirstWords() = runTest {
        val reader = reader()
        suspend fun locate(quote: String) = reader.locate(ReaderLocateInput(1, 1, 1, quote)).data().rects
        assertEquals(2, locate("linha com a funcao").size)
        assertEquals(2, locate("linha com a nada disso mais aqui").size)
        assertEquals(emptyList(), locate("outra coisa"))
        assertEquals(emptyList(), locate("   "))
    }

    @Test
    fun theLastPageReadIsRememberedWhileItExists() = runTest {
        val reader = reader()
        assertNull(reader.info(ReaderTargetInput(1, 1)).data().lastPage)
        reader.savePosition(ReaderPageInput(1, 1, 2)).data()
        assertEquals(2, reader.info(ReaderTargetInput(1, 1)).data().lastPage)
        reader.savePosition(ReaderPageInput(1, 1, 99)).data()
        assertNull(reader.info(ReaderTargetInput(1, 1)).data().lastPage)
        assertEquals(ErrorCode.UNSUPPORTED_FILE, reader.savePosition(ReaderPageInput(1, 2, 1)).code())
        assertEquals(ErrorCode.VALIDATION_ERROR, reader(writable = false).savePosition(ReaderPageInput(1, 1, 1)).code())
    }

    @Test
    fun reachingTheLastPageMarksTheMaterialAsReadAndLeavingItKeepsTheMark() = runTest {
        val reader = reader()
        suspend fun save(page: Int) = reader.savePosition(ReaderPageInput(1, 1, page)).data()
        fun mark() = memory.settings.filterKeys { it.startsWith("reader.read.") }.values.singleOrNull()
        save(1)
        assertNull(mark())
        save(2)
        assertEquals("1", mark())
        save(1)
        assertEquals("1", mark())

        // Unmarked by hand on the last page, it stays unmarked until the person comes to the end again.
        save(2)
        val key = memory.settings.keys.single { it.startsWith("reader.read.") }
        memory.settings = memory.settings + (key to "0")
        save(2)
        assertEquals("0", mark())
        save(1)
        save(2)
        assertEquals("1", mark())
    }

    @Test
    fun aPageIsDrawnOnceAndAHugeZoomIsLowered() = runTest {
        val reader = reader()
        reader.page(ReaderRenderInput(1, 1, 1, 1.0)).data()
        reader.page(ReaderRenderInput(1, 1, 1, 1.0)).data()
        assertEquals(1, pdf.drawn.size)
        for (page in 1..2) {
            for (step in 0 until 7) reader.page(ReaderRenderInput(1, 1, page, 1.0 + step * 0.25)).data()
        }
        reader.page(ReaderRenderInput(1, 1, 1, 1.0)).data()
        assertEquals(15, pdf.drawn.size)
        pdf.sizes = listOf(PageSize(10_000.0, 10_000.0))
        reader.page(ReaderRenderInput(1, 1, 1, 4.0)).data()
        assertEquals(0.4, pdf.drawn.last().first)
    }

    @Test
    fun miniaturesDoNotPushThePagesBeingReadOutOfTheCache() = runTest {
        val reader = reader()
        reader.page(ReaderRenderInput(1, 1, 1, 2.0)).data()
        // More miniatures than the pages the cache holds.
        (1..20).forEach { reader.page(ReaderRenderInput(1, 1, 1, 0.2 + it / 100.0)).data() }
        reader.page(ReaderRenderInput(1, 1, 1, 2.0)).data()
        assertEquals(1, pdf.drawn.count { it.first == 2.0 })
    }

    @Test
    fun aRectangleOfAPageBecomesAStoredPicture() = runTest {
        val cut = reader().cropRegion(ReaderCropInput(1, 1, 1, PageBox(0.9, 0.5, 0.5, 0.25))).data()
        assertEquals("image/png", cut.info.mime)
        assertEquals(1, files.stored.size)
        val area = checkNotNull(pdf.drawn.single().second)
        assertEquals(PixelArea(1487, 1169, 166, 586), area)
        val refused = reader(writable = false).cropRegion(ReaderCropInput(1, 1, 1, PageBox(0.0, 0.0, 1.0, 1.0)))
        assertEquals(ErrorCode.VALIDATION_ERROR, refused.code())
    }

    @Test
    fun aCutThatCannotBeDrawnIsAnErrorForThePersonAndNotAnExceptionThatClosesTheApp() = runTest {
        val failures = listOf(IllegalArgumentException("bad content"), IllegalStateException("bad"), OutOfMemoryError())
        for (failure in failures) {
            pdf.drawFails = failure
            val refused = reader().cropRegion(ReaderCropInput(1, 1, 1, PageBox(0.0, 0.0, 1.0, 1.0)))
            assertEquals(ErrorCode.INTERNAL_ERROR, refused.code())
            assertTrue(assertIs<Result.Fail>(refused).error.message.startsWith("Não foi possível recortar"))
        }
    }

    @Test
    fun aCutOfAHugePageNeverAsksForMorePixelsThanThePageLimit() = runTest {
        pdf.sizes = listOf(PageSize(14_400.0, 14_400.0))
        reader().cropRegion(ReaderCropInput(1, 1, 1, PageBox(0.0, 0.0, 1.0, 1.0))).data()
        val area = checkNotNull(pdf.drawn.single().second)
        assertTrue(area.width.toDouble() * area.height <= MAX_PIXELS * 1.01, "${area.width}x${area.height}")
    }

    @Test
    fun anyPositiveScaleIsTakenAndThePictureIsKeptWithinItsLimits() {
        for (scale in listOf(0.001, 0.25, 4.0, 4.05, 60.0)) ReaderRenderInput(1, 1, 1, scale)
        for (scale in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { ReaderRenderInput(1, 1, 1, scale) }
        }
        for (points in listOf(252.0 * 331, 595.0 * 842, 1600.0 * 2133, 14_400.0 * 14_400)) {
            for (asked in listOf(0.001, 1.0, 60.0)) {
                val scale = safeScale(asked, points)
                assertTrue(scale > 0 && scale * scale * points <= MAX_PIXELS * 1.0001, "$points at $asked: $scale")
            }
        }
    }
}
