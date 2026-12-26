/*
 * Filename: Pictures.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.ImageSweepInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64

private val MAX_PICTURE_HEIGHT = 320.dp
private val ZOOM_TOUCH_TARGET = 48.dp
private const val ZOOM_SHARE = 0.95f

/**
 * Removes, without telling, the pictures of a workspace that no item points to. The recent ones stay, as they may
 * belong to an item still being written. A failure changes nothing for the person: the next opening tries again.
 */
internal suspend fun removeUnusedPictures(core: CoreApi, workspaceId: Int) {
    try {
        core.images.sweep(ImageSweepInput(workspaceId))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
        // Only disk space is at stake.
    }
}

/** Turns the bytes of a PNG, JPEG, GIF or WebP file into a picture; `null` when they are not a picture. */
internal expect fun decodePicture(bytes: ByteArray): ImageBitmap?

/** The pixels of a picture as the bytes of a PNG file. */
internal expect fun encodePng(picture: ImageBitmap): ByteArray

/** A stored picture and whether it moves, which is lost when it is cut or turned. */
internal class LoadedPicture(val bitmap: ImageBitmap, val animated: Boolean)

/** Loads the pictures of a workspace once each; a picture that cannot be read stays `null`. */
class PictureLoader(private val core: CoreApi, private val workspaceId: Int) {
    private val cache = mutableMapOf<String, ImageBitmap?>()

    /** Stores the bytes of a picture the person chose and says what came of it. */
    suspend fun attach(bytes: ByteArray, confirmLarge: Boolean = false): Attached =
        when (val result = core.images.put(ImagePutInput(workspaceId, bytes, confirmLarge))) {
            is Result.Fail -> Attached.Failed(result.error.message)
            is Result.Ok -> result.data.ref?.let { Attached.Stored(it.hash) } ?: Attached.Large
        }

    suspend fun load(hash: String): ImageBitmap? {
        if (hash !in cache) cache[hash] = original(hash)?.bitmap
        return cache[hash]
    }

    /** Reads a picture from the workspace; `null` when it cannot be read. */
    internal suspend fun original(hash: String): LoadedPicture? {
        val data = (core.images.get(ImageGetInput(workspaceId, hash)) as? Result.Ok)?.data ?: return null
        val bitmap = decodePicture(Base64.decode(data.dataUrl.substringAfter("base64,"))) ?: return null
        return LoadedPicture(bitmap, data.mime == "image/gif")
    }
}

/** What attaching a picture came to. */
sealed interface Attached {
    data class Stored(val hash: String) : Attached

    /** The file is large and nothing was written until the person agrees. */
    data object Large : Attached

    data class Failed(val message: String) : Attached
}

/** The loader of the open workspace; `null` outside the shell (previews). */
val LocalPictures = staticCompositionLocalOf<PictureLoader?> { null }

/** The pictures of one field of an item, one under the other, or a note where one cannot be shown. */
@Composable
fun Pictures(images: JsonObject?, field: String, modifier: Modifier = Modifier) {
    val refs = picturesOf(images, field)
    if (refs.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        refs.forEachIndexed { index, ref -> Picture(ref, Modifier.testTag("picture-$field-$index")) }
    }
}

@Composable
private fun Picture(ref: ImageRef, modifier: Modifier) {
    val loader = LocalPictures.current
    var bitmap: ImageBitmap? by remember(ref.hash) { mutableStateOf(null) }
    var failed by remember(ref.hash) { mutableStateOf(false) }
    LaunchedEffect(ref.hash, loader) {
        val loaded = loader?.load(ref.hash)
        bitmap = loaded
        failed = loaded == null
    }
    var zoomed by remember(ref.hash) { mutableStateOf(false) }
    val shown = bitmap
    if (shown != null && zoomed) PictureZoom(shown, ref.alt) { zoomed = false }
    when {
        shown != null ->
            Image(
                shown,
                ref.alt,
                modifier.fillMaxWidth().heightIn(max = MAX_PICTURE_HEIGHT)
                    .clickable(onClickLabel = "Ampliar") { zoomed = true },
                alignment = Alignment.CenterStart,
                contentScale = ContentScale.Fit,
            )

        failed ->
            Text(
                "[imagem não encontrada" + (ref.alt?.let { ": $it" } ?: "") + "]",
                modifier,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    }
}

/** A picture as large as the window lets it be, over the screen: Esc, a click outside or the button close it. */
@Composable
private fun PictureZoom(picture: ImageBitmap, description: String?, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxWidth(ZOOM_SHARE).fillMaxHeight(ZOOM_SHARE).testTag("picture-zoom"),
            shape = MaterialTheme.shapes.large,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(description ?: "Imagem", style = MaterialTheme.typography.titleMedium)
                Image(picture, description, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                TextButton(
                    onClose,
                    Modifier.align(Alignment.End).heightIn(min = ZOOM_TOUCH_TARGET).testTag("picture-zoom-close"),
                ) {
                    Text("Fechar")
                }
            }
        }
    }
}
