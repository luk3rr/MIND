/*
 * Filename: PdfDocument.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/** A PDF opened with the platform renderer; pages are drawn on demand at the width the screen asks for. */
class PdfDocument private constructor(private val descriptor: ParcelFileDescriptor) : AutoCloseable {
    private val renderer = PdfRenderer(descriptor)
    val pageCount: Int get() = renderer.pageCount

    /** The page as a bitmap [widthPx] wide, on a white background, keeping the aspect ratio. */
    @Synchronized
    fun render(index: Int, widthPx: Int): Bitmap = renderer.openPage(index).use { page ->
        val height = (widthPx.toLong() * page.height / page.width).toInt().coerceAtLeast(1)
        Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    @Synchronized
    override fun close() {
        renderer.close()
        descriptor.close()
    }

    companion object {
        /** Copies an app asset to the cache (the renderer needs a seekable file) and opens it. */
        fun fromAsset(context: Context, assetName: String): PdfDocument {
            val file = File(context.cacheDir, assetName)
            context.assets.open(assetName).use { input -> file.outputStream().use { input.copyTo(it) } }
            return PdfDocument(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
        }
    }
}
