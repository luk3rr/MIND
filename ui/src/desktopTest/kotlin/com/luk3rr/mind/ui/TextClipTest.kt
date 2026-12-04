/*
 * Filename: TextClipTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import com.luk3rr.mind.ui.app.textClip
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import kotlin.test.Test
import kotlin.test.assertEquals

class TextClipTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun theClipboardEntryHoldsTheCopiedText() {
        val entry = textClip("K7QD-M2PX-9WTF").nativeClipEntry as Transferable
        assertEquals("K7QD-M2PX-9WTF", entry.getTransferData(DataFlavor.stringFlavor))
    }
}
