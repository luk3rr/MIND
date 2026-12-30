/*
 * Filename: contract/ReaderDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_FIND = 200
private const val MAX_QUOTE = 2000

private fun target(workspaceId: Int, materialId: Int, page: Int = 1) {
    require(workspaceId >= 1) { "workspaceId starts at 1" }
    require(materialId >= 1) { "materialId starts at 1" }
    require(page >= 1) { "page starts at 1" }
}

/** A box on a page: in PDF points from its top left corner, or in fractions of the page where said so. */
@Serializable
data class PageBox(val x: Double, val y: Double, val width: Double, val height: Double)

/** The size of a page in PDF points. */
@Serializable
data class PageSize(val width: Double, val height: Double)

/** `reader:info` input. */
@Serializable
data class ReaderTargetInput(val workspaceId: Int, val materialId: Int) {
    init {
        target(workspaceId, materialId)
    }
}

/** `reader:info` answer; [lastPage] is where the person stopped. */
@Serializable
data class ReaderInfo(val title: String, val pageCount: Int, val pages: List<PageSize>, val lastPage: Int?)

/** One entry of the table of contents a PDF carries: the page it points at and how deep it is, from 0. */
@Serializable
data class OutlineEntry(val title: String, val page: Int, val level: Int)

/** `reader:outline` answer, in the order of the document; empty when the PDF has no table of contents. */
@Serializable
data class ReaderOutline(val entries: List<OutlineEntry>)

/** `reader:text` and `reader:savePosition` input. */
@Serializable
data class ReaderPageInput(val workspaceId: Int, val materialId: Int, val page: Int) {
    init {
        target(workspaceId, materialId, page)
    }
}

/** `reader:page` input; any [scale] is taken, and `safeScale` limits the picture that is drawn. */
@Serializable
data class ReaderRenderInput(val workspaceId: Int, val materialId: Int, val page: Int, val scale: Double) {
    init {
        target(workspaceId, materialId, page)
        require(scale > 0 && scale.isFinite()) { "scale is a positive number" }
    }
}

/** `reader:page` answer: the page drawn as a PNG. */
class PageImage(val png: ByteArray, val width: Int, val height: Int)

/** One line of text of a page, where it is drawn. */
@Serializable
data class TextLine(val text: String, val x: Double, val y: Double, val width: Double, val height: Double)

/** `reader:text` answer. */
@Serializable
data class PageTextView(val width: Double, val height: Double, val lines: List<TextLine>)

/**
 * One line of a page for selecting text: [edges] has one more position than [text] has characters, and character `i`
 * lies between `edges[i]` and `edges[i + 1]` (points from the left of the page); [y] and [height] are the line's.
 */
@Serializable
data class LayoutLine(val text: String, val edges: List<Double>, val y: Double, val height: Double)

/** `reader:layout` answer; [recognized] is `true` when the lines were read from the picture of a scanned page. */
@Serializable
data class PageLayout(val width: Double, val height: Double, val lines: List<LayoutLine>, val recognized: Boolean)

/** `reader:search` input. */
@Serializable
data class ReaderSearchInput(val workspaceId: Int, val materialId: Int, val query: String) {
    init {
        target(workspaceId, materialId)
        require(query.length in 1..MAX_FIND) { "query has 1 to $MAX_FIND characters" }
    }
}

/** One occurrence of a searched text: a box for each line it spans. */
@Serializable
data class ReaderHit(val page: Int, val rects: List<PageBox>)

/** `reader:search` answer; [truncated] when there were more occurrences than the reader keeps. */
@Serializable
data class ReaderSearch(val hits: List<ReaderHit>, val truncated: Boolean)

/** `reader:locate` input. */
@Serializable
data class ReaderLocateInput(val workspaceId: Int, val materialId: Int, val page: Int, val quote: String) {
    init {
        target(workspaceId, materialId, page)
        require(quote.length in 1..MAX_QUOTE) { "quote has 1 to $MAX_QUOTE characters" }
    }
}

/** `reader:locate` answer. */
@Serializable
data class ReaderLocation(val rects: List<PageBox>)

/** `reader:cropRegion` input; [rect] is in fractions of the page. */
@Serializable
data class ReaderCropInput(val workspaceId: Int, val materialId: Int, val page: Int, val rect: PageBox) {
    init {
        target(workspaceId, materialId, page)
        require(rect.x in 0.0..1.0 && rect.y in 0.0..1.0) { "the corner is inside the page" }
        require(rect.width > 0 && rect.width <= 1 && rect.height > 0 && rect.height <= 1) { "the size is a fraction" }
    }
}

/** `reader:cropRegion` answer: the picture cut from the page, already stored. */
@Serializable
data class CroppedImage(val ref: ImageRef, val info: StoredImageInfo)
