/*
 * Filename: Pictures.desktop.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap

internal actual fun decodePicture(bytes: ByteArray): ImageBitmap? = try {
    org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
} catch (
    @Suppress("SwallowedException") error: IllegalArgumentException,
) {
    null
}

internal actual fun encodePng(picture: ImageBitmap): ByteArray = checkNotNull(
    org.jetbrains.skia.Image.makeFromBitmap(picture.asSkiaBitmap())
        .encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG),
) { "the picture could not be encoded" }.bytes
