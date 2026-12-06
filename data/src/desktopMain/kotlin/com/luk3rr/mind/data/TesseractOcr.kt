/*
 * Filename: TesseractOcr.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import org.bytedeco.javacpp.BytePointer
import org.bytedeco.tesseract.TessBaseAPI
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream

private val LANGUAGES = listOf("por", "eng")
private const val RESOLUTION = 200

/** What the OCR read on a page, and how sure it is (0 to 100). */
internal class OcrPage(val text: String, val confidence: Double)

internal fun interface OcrEngine : AutoCloseable {
    /** Reads a page drawn in shades of gray. */
    fun recognize(image: BufferedImage): OcrPage

    /** Lets go of what the engine holds; an engine with nothing to release keeps this empty. */
    override fun close() {}
}

/** Unpacks the language data that comes with the app into [target], where Tesseract reads it from. */
internal fun ensureLanguageData(target: File): File {
    target.mkdirs()
    for (language in LANGUAGES) {
        val destination = File(target, "$language.traineddata")
        if (destination.isFile) continue
        val packed = checkNotNull(TesseractOcr::class.java.getResourceAsStream("/tessdata/$language.traineddata.gz"))
        val partial = File(target, "$language.partial")
        GZIPInputStream(packed).use { Files.copy(it, partial.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
    return target
}

/** OCR with the Tesseract that comes with the app: nothing to install and no network. */
internal class TesseractOcr(private val dataFolder: File) : OcrEngine {
    // Started on the first scanned page and kept: loading the languages takes a while. Closing ends it, and a page
    // read afterwards starts it again.
    private var api: TessBaseAPI? = null

    private fun started(): TessBaseAPI = api ?: run {
        val folder = ensureLanguageData(dataFolder)
        val created = TessBaseAPI()
        if (created.Init(folder.absolutePath, LANGUAGES.joinToString("+")) != 0) {
            created.close()
            error("o Tesseract não iniciou")
        }
        created.also { api = it }
    }

    /** Ends the engine, so Tesseract frees its caches before the process exits. */
    @Synchronized
    override fun close() {
        val running = api ?: return
        api = null
        running.End()
        running.close()
    }

    @Synchronized
    override fun recognize(image: BufferedImage): OcrPage {
        require(image.type == BufferedImage.TYPE_BYTE_GRAY) { "the page must be gray" }
        val api = started()
        val pixels = (image.raster.dataBuffer as DataBufferByte).data
        BytePointer(*pixels).use { data ->
            api.SetImage(data, image.width, image.height, 1, image.width)
            api.SetSourceResolution(RESOLUTION)
            val text = api.GetUTF8Text()
            try {
                return OcrPage(text?.getString(Charsets.UTF_8).orEmpty(), api.MeanTextConf().toDouble())
            } finally {
                text?.deallocate()
                api.Clear()
            }
        }
    }
}
