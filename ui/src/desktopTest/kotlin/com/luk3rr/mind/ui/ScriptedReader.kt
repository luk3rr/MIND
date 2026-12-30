/*
 * Filename: ScriptedReader.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.core.ReaderApi
import com.luk3rr.mind.core.contract.CroppedImage
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageBox
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.PageTextView
import com.luk3rr.mind.core.contract.ReaderCropInput
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderLocateInput
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderPageInput
import com.luk3rr.mind.core.contract.ReaderRenderInput
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.ReaderSearchInput
import com.luk3rr.mind.core.contract.ReaderTargetInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StoredImageInfo
import com.luk3rr.mind.core.contract.TextLine
import com.luk3rr.mind.core.contract.fail
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

private const val WIDTH = 595
private const val HEIGHT = 842

private val sheet: ByteArray = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB).let { image ->
    val graphics = image.createGraphics()
    graphics.color = Color.WHITE
    graphics.fillRect(0, 0, WIDTH, HEIGHT)
    graphics.color = Color.BLACK
    graphics.drawString("Primeira página com função.", 50, 62)
    graphics.dispose()
    ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
}

/** A PDF of A4 pages that answers from lists and remembers what it was asked. */
class ScriptedReader(var pages: Int = 3, override var available: Boolean = true, var title: String = "Apostila") :
    ReaderApi {
    var pageSize = PageSize(595.0, 842.0)

    /** What drawing a page throws, as an engine that cannot draw it would. */
    var drawError: Throwable? = null
    var lastPage: Int? = null
    var failure: String? = null
    var hits: List<ReaderHit> = emptyList()
    val opened = mutableListOf<Int>()
    val drawn = mutableListOf<Pair<Int, Double>>()
    val saved = mutableListOf<Int>()
    val searched = mutableListOf<String>()
    val located = mutableListOf<Pair<Int, String>>()

    override suspend fun info(input: ReaderTargetInput): Result<ReaderInfo> {
        opened += input.materialId
        return failure?.let { fail(ErrorCode.PDF_PROTECTED, it) }
            ?: Result.Ok(ReaderInfo(title, pages, List(pages) { pageSize }, lastPage))
    }

    var contents: List<OutlineEntry> = emptyList()

    override suspend fun outline(input: ReaderTargetInput) = Result.Ok(ReaderOutline(contents))

    override suspend fun page(input: ReaderRenderInput): Result<PageImage> {
        drawn += input.page to input.scale
        drawError?.let { throw it }
        return Result.Ok(PageImage(sheet, WIDTH, HEIGHT))
    }

    var lines: List<TextLine> = emptyList()
    val cropped = mutableListOf<ReaderCropInput>()

    override suspend fun text(input: ReaderPageInput) = Result.Ok(PageTextView(595.0, 842.0, lines))

    /** The lines of a page as set for the test; without a set one, [lines] with every character as wide as the next. */
    var layouts: Map<Int, PageLayout> = emptyMap()
    val laidOut = mutableListOf<Int>()

    override suspend fun layout(input: ReaderPageInput): Result<PageLayout> {
        laidOut += input.page
        val set = layouts[input.page]
        return Result.Ok(set ?: PageLayout(595.0, 842.0, lines.map(::layoutLineOf), false))
    }

    override suspend fun search(input: ReaderSearchInput): Result<ReaderSearch> {
        searched += input.query
        return Result.Ok(ReaderSearch(hits, false))
    }

    override suspend fun locate(input: ReaderLocateInput): Result<ReaderLocation> {
        located += input.page to input.quote
        return Result.Ok(ReaderLocation(listOf(PageBox(50.0, 600.0, 140.0, 15.0))))
    }

    override suspend fun savePosition(input: ReaderPageInput): Result<EmptyOutput> {
        saved += input.page
        return Result.Ok(EmptyOutput())
    }

    override suspend fun cropRegion(input: ReaderCropInput): Result<CroppedImage> {
        cropped += input
        return Result.Ok(CroppedImage(ImageRef("a".repeat(64)), StoredImageInfo("image/png", 10, 2, 2, false)))
    }
}

/** A line whose characters are all of the same width, spread over the width of the line. */
private fun layoutLineOf(line: TextLine): LayoutLine {
    val step = line.width / line.text.length.coerceAtLeast(1)
    return LayoutLine(line.text, List(line.text.length + 1) { line.x + step * it }, line.y, line.height)
}
