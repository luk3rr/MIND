/*
 * Filename: BookWindows.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** The books of the Acervo open in windows of their own, which stay open while the person moves around the app. */
@Composable
internal fun BookWindows(acervo: AcervoModel, keyboardHints: Boolean) {
    val host = LocalReaderWindows.current ?: return
    val canWrite = acervo.view?.canWrite == true
    acervo.windows.toList().forEach { window ->
        key(window.book.uid) {
            val title = window.model.info?.title ?: window.book.title
            host.Open(title, window.raised, { acervo.closeWindow(window) }) {
                val focus = LocalWindowInfo.current
                LaunchedEffect(focus, window) { snapshotFlow { focus.isWindowFocused }.collect { window.focused = it } }
                DisposableEffect(window) { onDispose { window.focused = false } }
                CompositionLocalProvider(LocalPdfReader provides null, LocalPdfWindow provides null) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        ReaderScreen(window.model, window.novo, canWrite, keyboardHints, Modifier.padding(16.dp))
                    }
                }
            }
        }
    }
}
