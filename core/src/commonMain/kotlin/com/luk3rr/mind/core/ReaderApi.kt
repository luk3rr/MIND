/*
 * Filename: ReaderApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.CroppedImage
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.PageTextView
import com.luk3rr.mind.core.contract.ReaderCropInput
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
import com.luk3rr.mind.core.reader.ReaderService

/** The reader of the original PDF of a material: the `reader:*` channels. */
interface ReaderApi {
    /** Whether this device can show PDF files. */
    val available: Boolean

    suspend fun info(input: ReaderTargetInput): Result<ReaderInfo>

    /** The table of contents of the PDF. */
    suspend fun outline(input: ReaderTargetInput): Result<ReaderOutline>

    suspend fun page(input: ReaderRenderInput): Result<PageImage>

    suspend fun text(input: ReaderPageInput): Result<PageTextView>

    /** The lines of a page with the place of each character; a page that is a picture is read first. */
    suspend fun layout(input: ReaderPageInput): Result<PageLayout>

    suspend fun search(input: ReaderSearchInput): Result<ReaderSearch>

    suspend fun locate(input: ReaderLocateInput): Result<ReaderLocation>

    suspend fun savePosition(input: ReaderPageInput): Result<EmptyOutput>

    /** Cuts a rectangle of a page at 200 dpi and stores it as a picture. */
    suspend fun cropRegion(input: ReaderCropInput): Result<CroppedImage>
}

internal class ReaderApiImpl(private val reader: ReaderService) : ReaderApi {
    override val available: Boolean get() = reader.available

    override suspend fun info(input: ReaderTargetInput) = reader.info(input)

    override suspend fun outline(input: ReaderTargetInput) = reader.outline(input)

    override suspend fun page(input: ReaderRenderInput) = reader.page(input)

    override suspend fun text(input: ReaderPageInput) = reader.text(input)

    override suspend fun layout(input: ReaderPageInput) = reader.layout(input)

    override suspend fun search(input: ReaderSearchInput) = reader.search(input)

    override suspend fun locate(input: ReaderLocateInput) = reader.locate(input)

    override suspend fun savePosition(input: ReaderPageInput) = reader.savePosition(input)

    override suspend fun cropRegion(input: ReaderCropInput) = reader.cropRegion(input)
}
