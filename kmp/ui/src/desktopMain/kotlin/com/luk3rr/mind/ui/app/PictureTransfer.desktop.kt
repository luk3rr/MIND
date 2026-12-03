/*
 * Filename: PictureTransfer.desktop.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import com.luk3rr.mind.core.images.MAX_IMAGE_BYTES
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import javax.imageio.ImageIO
import javax.swing.ImageIcon

internal actual fun clipboardPictures(): List<ByteArray> =
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null)?.let(::picturesIn) }
        .getOrNull().orEmpty()

/**
 * The pictures of what was copied: the picture files, or the picture itself when no text came with it. Text that
 * happens to bring a drawing of itself, as from a spreadsheet, stays text.
 */
internal fun picturesIn(content: Transferable): List<ByteArray> {
    if (content.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        val files = (content.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>()
        return read(files.filter { it.extension.lowercase() in PICTURE_EXTENSIONS })
    }
    if (content.isDataFlavorSupported(DataFlavor.stringFlavor)) return emptyList()
    if (!content.isDataFlavorSupported(DataFlavor.imageFlavor)) return emptyList()
    return listOfNotNull(png(content.getTransferData(DataFlavor.imageFlavor) as Image))
}

/**
 * The bytes of the dropped files, given as `file:` addresses. Every file is offered, so that one that is not a picture
 * is refused with a message; no more is read of a file than it takes to know that it is too large.
 */
internal fun droppedFiles(addresses: List<String>): List<ByteArray> =
    read(addresses.mapNotNull { runCatching { File(URI(it)) }.getOrNull() })

private fun read(files: List<File>): List<ByteArray> = files.mapNotNull { file ->
    runCatching { file.inputStream().use { it.readNBytes(MAX_IMAGE_BYTES + 1) } }.getOrNull()
}

private fun png(image: Image): ByteArray? {
    // The icon waits until the picture is whole, which tells its size.
    val whole = ImageIcon(image).image
    val width = whole.getWidth(null)
    val height = whole.getHeight(null)
    if (width <= 0 || height <= 0) return null
    val drawn = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val graphics = drawn.createGraphics()
    graphics.drawImage(whole, 0, 0, null)
    graphics.dispose()
    return ByteArrayOutputStream().also { ImageIO.write(drawn, "png", it) }.toByteArray()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal actual fun Modifier.droppedPictures(onOver: (Boolean) -> Unit, onDrop: (List<ByteArray>) -> Unit): Modifier {
    val over = rememberUpdatedState(onOver)
    val drop = rememberUpdatedState(onDrop)
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = over.value(true)

            override fun onExited(event: DragAndDropEvent) = over.value(false)

            override fun onEnded(event: DragAndDropEvent) = over.value(false)

            override fun onDrop(event: DragAndDropEvent): Boolean {
                over.value(false)
                val files = event.dragData() as? DragData.FilesList ?: return false
                drop.value(droppedFiles(files.readFiles()))
                return true
            }
        }
    }
    return dragAndDropTarget({ it.dragData() is DragData.FilesList }, target)
}
