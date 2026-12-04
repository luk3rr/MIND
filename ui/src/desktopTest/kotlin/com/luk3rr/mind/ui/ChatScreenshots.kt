/*
 * Filename: ChatScreenshots.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.theme.MindTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the chat, inside the app; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class ChatScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun core() = ScriptedCore(
        ScriptedStudy(cards(1)),
        library = library(),
        chat = ScriptedChat(mutableListOf(reply(1, "Existe vida em Marte?", false), reply(2, "O que a membrana faz?"))),
    )

    private fun shoot(name: String, dark: Boolean, width: Int, height: Int, scrollTo: String? = null) {
        val target = folder ?: return
        runComposeUiTest {
            val core = core()
            setContent {
                MindTheme(darkTheme = dark) {
                    Surface(Modifier.width(width.dp).height(height.dp), color = MaterialTheme.colorScheme.background) {
                        MindApp({ core }, "/data", { NOW }, { 0 }, true)
                    }
                }
            }
            onNodeWithText("Abrir").performClick()
            onNodeWithTag("open-1").performClick()
            waitForIdle()
            goTo(Section.CHAT)
            waitForIdle()
            mainClock.advanceTimeBy(400)
            waitForIdle()
            scrollTo?.let { onNodeWithTag(it).performScrollTo() }
            waitForIdle()
            target.mkdirs()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    @Test
    fun screens() {
        shoot("chat-1-desktop-escuro", true, 1000, 900)
        shoot("chat-2-tablet-claro", false, 800, 1280)
    }
}
