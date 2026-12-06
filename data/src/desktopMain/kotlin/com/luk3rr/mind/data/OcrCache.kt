/*
 * Filename: OcrCache.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The words the OCR found on scanned pages, in points of the page, one file for each page under [root]. They are made
 * again when missing, so the folder can be deleted at any time; they are not part of the person's data.
 */
internal class OcrCache(private val root: File) {
    /** The folder of a PDF, named after where it is, its size and when it changed, so no other file reads it. */
    private fun folderOf(pdf: File): File {
        val identity = "${pdf.absolutePath}|${pdf.length()}|${pdf.lastModified()}"
        val name = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).joinToString("") {
            "%02x".format(it)
        }
        return File(root, name)
    }

    /** The words saved for a page, or `null` when there are none or the file cannot be read. */
    fun read(pdf: File, page: Int): List<OcrWord>? = try {
        val file = File(folderOf(pdf), "$page.json")
        if (!file.isFile) {
            null
        } else {
            Json.parseToJsonElement(file.readText()).jsonArray.map { word ->
                val box = word.jsonObject
                OcrWord(
                    box.getValue("t").jsonPrimitive.content,
                    checkNotNull(box.getValue("x").jsonPrimitive.doubleOrNull),
                    checkNotNull(box.getValue("y").jsonPrimitive.doubleOrNull),
                    checkNotNull(box.getValue("w").jsonPrimitive.doubleOrNull),
                    checkNotNull(box.getValue("h").jsonPrimitive.doubleOrNull),
                    checkNotNull(box.getValue("l").jsonPrimitive.intOrNull),
                )
            }
        }
    } catch (
        @Suppress("TooGenericExceptionCaught", "SwallowedException") unreadable: Exception,
    ) {
        // A damaged or half-written file is the same as no file: the page is read again.
        null
    }

    /** Saves the words of a page in one step; a failure to save only means the page is read again next time. */
    fun write(pdf: File, page: Int, words: List<OcrWord>) {
        try {
            val folder = folderOf(pdf).also { it.mkdirs() }
            val text = JsonArray(
                words.map {
                    JsonObject(
                        mapOf(
                            "t" to JsonPrimitive(it.text),
                            "x" to JsonPrimitive(it.x),
                            "y" to JsonPrimitive(it.y),
                            "w" to JsonPrimitive(it.width),
                            "h" to JsonPrimitive(it.height),
                            "l" to JsonPrimitive(it.line),
                        ),
                    )
                },
            ).toString()
            val partial = File(folder, "$page.partial")
            partial.writeText(text)
            Files.move(partial.toPath(), File(folder, "$page.json").toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (
            @Suppress("SwallowedException") unsaved: java.io.IOException,
        ) {
            // Nothing breaks: the page is read again.
        }
    }
}
