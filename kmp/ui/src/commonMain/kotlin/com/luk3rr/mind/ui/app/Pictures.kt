/*
 * Filename: Pictures.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.Result
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64

private val MAX_PICTURE_HEIGHT = 320.dp

/** Turns the bytes of a PNG, JPEG, GIF or WebP file into a picture; `null` when they are not a picture. */
internal expect fun decodePicture(bytes: ByteArray): ImageBitmap?

/** One picture of an item: its hash and the description shown when it cannot be. */
internal data class PictureRef(val hash: String, val alt: String?)

/** The pictures of [field] of an item, in display order (the `images` map of the contract). */
internal fun picturesOf(images: JsonObject?, field: String): List<PictureRef> =
    (images?.get(field) as? JsonArray).orEmpty().mapNotNull {
        val ref = it.jsonObject
        (ref["hash"] as? JsonPrimitive)?.content?.let { hash ->
            PictureRef(hash, (ref["alt"] as? JsonPrimitive)?.content)
        }
    }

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
        if (hash in cache) return cache[hash]
        val bitmap = (core.images.get(ImageGetInput(workspaceId, hash)) as? Result.Ok)?.data?.let {
            decodePicture(Base64.decode(it.dataUrl.substringAfter("base64,")))
        }
        cache[hash] = bitmap
        return bitmap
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
private fun Picture(ref: PictureRef, modifier: Modifier) {
    val loader = LocalPictures.current
    var bitmap: ImageBitmap? by remember(ref.hash) { mutableStateOf(null) }
    var failed by remember(ref.hash) { mutableStateOf(false) }
    LaunchedEffect(ref.hash, loader) {
        val loaded = loader?.load(ref.hash)
        bitmap = loaded
        failed = loaded == null
    }
    val shown = bitmap
    when {
        shown != null ->
            Image(
                shown,
                ref.alt,
                modifier.fillMaxWidth().heightIn(max = MAX_PICTURE_HEIGHT),
                alignment = androidx.compose.ui.Alignment.CenterStart,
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
