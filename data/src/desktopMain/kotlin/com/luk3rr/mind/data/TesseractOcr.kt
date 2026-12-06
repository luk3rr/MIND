/*
 * Filename: TesseractOcr.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import org.bytedeco.javacpp.BytePointer
import org.bytedeco.tesseract.TessBaseAPI
import org.bytedeco.tesseract.global.tesseract.RIL_TEXTLINE
import org.bytedeco.tesseract.global.tesseract.RIL_WORD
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

/** A word the OCR read: where it is in the picture, in pixels, and the number of its line (from 1). */
internal class OcrWord(
    val text: String,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
    val line: Int,
)

internal fun interface OcrEngine : AutoCloseable {
    /** Reads a page drawn in shades of gray. */
    fun recognize(image: BufferedImage): OcrPage

    /** The words of a page drawn in shades of gray, in reading order; an engine that cannot place words gives none. */
    fun words(image: BufferedImage): List<OcrWord> = emptyList()

    /** Lets go of what the engine holds; an engine with nothing to release keeps this empty. */
    override fun close() {}
}

/** Unpacks the language data that comes with the app into [target], where Tesseract reads it from. */
internal fun ensureLanguageData(target: File): File = synchronized(UNPACKING) {
    target.mkdirs()
    for (language in LANGUAGES) {
        val destination = File(target, "$language.traineddata")
        if (destination.isFile) continue
        val packed = checkNotNull(TesseractOcr::class.java.getResourceAsStream("/tessdata/$language.traineddata.gz"))
        val partial = File(target, "$language.partial")
        GZIPInputStream(packed).use { Files.copy(it, partial.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
    target
}

/** The readers of pages (the import and the reader) may start together and unpack the same files. */
private val UNPACKING = Any()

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
    override fun words(image: BufferedImage): List<OcrWord> {
        require(image.type == BufferedImage.TYPE_BYTE_GRAY) { "the page must be gray" }
        val api = started()
        val pixels = (image.raster.dataBuffer as DataBufferByte).data
        BytePointer(*pixels).use { data ->
            api.SetImage(data, image.width, image.height, 1, image.width)
            api.SetSourceResolution(RESOLUTION)
            try {
                return if (api.Recognize(null) == 0) wordsOf(api) else emptyList()
            } finally {
                api.Clear()
            }
        }
    }

    private fun wordsOf(api: TessBaseAPI): List<OcrWord> {
        val iterator = api.GetIterator() ?: return emptyList()
        val found = mutableListOf<OcrWord>()
        val left = IntArray(1)
        val top = IntArray(1)
        val right = IntArray(1)
        val bottom = IntArray(1)
        var line = 1
        do {
            val text = iterator.GetUTF8Text(RIL_WORD)
            val word = text?.getString(Charsets.UTF_8).orEmpty().trim()
            text?.deallocate()
            if (word.isNotEmpty() && iterator.BoundingBox(RIL_WORD, left, top, right, bottom)) {
                found += OcrWord(
                    word,
                    left[0].toDouble(),
                    top[0].toDouble(),
                    (right[0] - left[0]).toDouble(),
                    (bottom[0] - top[0]).toDouble(),
                    line,
                )
            }
            if (iterator.IsAtFinalElement(RIL_TEXTLINE, RIL_WORD)) line += 1
        } while (iterator.Next(RIL_WORD))
        return found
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
