/*
 * Filename: Pictures.android.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun decodePicture(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

internal actual fun encodePng(picture: ImageBitmap): ByteArray {
    val bytes = java.io.ByteArrayOutputStream()
    check(picture.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 0, bytes)) { "the picture was not encoded" }
    return bytes.toByteArray()
}
