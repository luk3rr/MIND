/*
 * Filename: PictureTransferTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.luk3rr.mind.ui.app.LocalClipboardPictures
import com.luk3rr.mind.ui.app.LocalPictures
import com.luk3rr.mind.ui.app.PictureEditor
import com.luk3rr.mind.ui.app.PictureLoader
import com.luk3rr.mind.ui.app.droppedFiles
import com.luk3rr.mind.ui.app.picturesIn
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Copied(private val contents: Map<DataFlavor, Any>) : Transferable {
    override fun getTransferDataFlavors() = contents.keys.toTypedArray()

    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor in contents

    override fun getTransferData(flavor: DataFlavor) = contents[flavor] ?: throw UnsupportedFlavorException(flavor)
}

@OptIn(ExperimentalTestApi::class)
class PictureTransferTest {
    private val api = ScriptedImages()
    private var images = JsonObject(emptyMap())

    private fun ComposeUiTest.editor(clipboard: List<ByteArray>) {
        val loader = PictureLoader(ScriptedCore(ScriptedStudy(cards(1)), images = api), 1)
        setContent {
            var current by mutableStateOf(images)
            CompositionLocalProvider(LocalPictures provides loader, LocalClipboardPictures provides { clipboard }) {
                PictureEditor(current, "front", "frente", {
                    OutlinedTextField("Texto", {}, Modifier.testTag("text"))
                }) {
                    current = it
                    images = it
                }
            }
        }
    }

    private fun ComposeUiTest.paste() {
        onNodeWithTag("text").requestFocus()
        onNodeWithTag("text").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.V) } }
        waitForIdle()
    }

    @Test
    fun pastingPicturesInTheTextOfAFieldAttachesThemInOrder() = runComposeUiTest {
        editor(listOf(byteArrayOf(1), byteArrayOf(2)))
        paste()

        assertEquals(listOf(1, 2), api.put.map { it.bytes.single().toInt() })
        assertEquals(2, images.getValue("front").jsonArray.size)
        onNodeWithTag("text").assertTextContains("Texto")
    }

    @Test
    fun aKeyWithoutAPictureOnTheClipboardAttachesNothing() = runComposeUiTest {
        editor(emptyList())
        paste()

        assertTrue(api.put.isEmpty())
    }

    @Test
    fun aRefusedPictureSaysWhyAndTheOthersStay() = runComposeUiTest {
        editor(listOf(ByteArray(0), byteArrayOf(2)))
        paste()

        onNodeWithTag("picture-error-front").assertTextContains("Este formato de imagem não é aceito.")
        assertEquals(1, images.getValue("front").jsonArray.size)
    }

    @Test
    fun aLargePastedPictureWaitsForTheYes() = runComposeUiTest {
        editor(listOf(ByteArray(2000) { 1 }))
        paste()

        assertTrue(images.isEmpty())
        onNodeWithTag("picture-large-yes-front").performClick()
        waitForIdle()
        assertEquals(1, images.getValue("front").jsonArray.size)
    }

    @Test
    fun aCopiedDrawingBecomesAPngButCopiedTextStaysText() {
        val drawing = BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB)
        val alone = picturesIn(Copied(mapOf(DataFlavor.imageFlavor to drawing))).single()
        val read = ImageIO.read(alone.inputStream())
        assertEquals(4 to 3, read.width to read.height)

        val withText = Copied(mapOf(DataFlavor.imageFlavor to drawing, DataFlavor.stringFlavor to "A1"))
        assertTrue(picturesIn(withText).isEmpty())
        assertTrue(picturesIn(Copied(mapOf(DataFlavor.stringFlavor to "text"))).isEmpty())
        assertTrue(picturesIn(Copied(emptyMap())).isEmpty())
    }

    @Test
    fun copiedPictureFilesAreReadAndDroppedFilesAreAllOffered() {
        val folder = Files.createTempDirectory("mind-drop").toFile()
        try {
            droppedAndCopied(folder)
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun droppedAndCopied(folder: File) {
        val picture = File(folder, "um desenho.PNG").also { it.writeBytes(byteArrayOf(1, 2)) }
        val notes = File(folder, "notes.txt").also { it.writeText("n") }

        val copied = Copied(
            mapOf(DataFlavor.javaFileListFlavor to listOf(picture, notes), DataFlavor.stringFlavor to picture.path),
        )
        assertContentEquals(byteArrayOf(1, 2), picturesIn(copied).single())

        val addresses = listOf(picture, notes, folder).map { it.toURI().toString() } + "not an address"
        assertEquals(listOf(2, 1), droppedFiles(addresses).map { it.size })
    }
}
