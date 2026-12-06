/*
 * Filename: TagPickerScreenshots.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.ThemeChoice
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

private class DarkOrLight(private val dark: Boolean) : SessionMemory {
    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? =
        if (key == "theme") (if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT).name else null
}

/** Pictures of the tag picker in the card editor; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class TagPickerScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun ComposeUiTest.save(name: String) {
        ImageIO.write(
            onNode(isDialog()).captureToImage().toAwtImage(),
            "png",
            File(folder.also { it?.mkdirs() }, "$name.png"),
        )
    }

    private fun ComposeUiTest.addTag(tag: String) {
        onNodeWithTag("task-new-tag").performScrollTo().performTextInput(tag)
        onNodeWithTag("task-new-tag").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
    }

    @Test
    fun screens() {
        if (folder == null) return
        for ((suffix, dark) in listOf("escuro" to true, "claro" to false)) {
            runComposeUiTest {
                show(
                    ScriptedCore(ScriptedStudy(cards(1)), planning = ScriptedPlanning("Álgebra" to null)),
                    width = 1100,
                    memory = DarkOrLight(dark),
                )
                goTo(Section.PLANO)
                waitForIdle()
                onNodeWithTag("band-s0").performClick()
                for (title in listOf("primeira", "segunda")) {
                    onNodeWithTag("board-new-task").performClick()
                    onNodeWithTag("task-title").performTextInput(title)
                    waitForIdle()
                    if (title == "primeira") listOf("base", "prova", "projeto").forEach { addTag(it) }
                    if (title == "segunda") {
                        addTag("lista")
                        save("vazio-$suffix")
                        onNodeWithTag("task-new-tag").performTextInput("pro")
                        onNodeWithTag("task-new-tag").performKeyInput { pressKey(Key.DirectionDown) }
                        waitForIdle()
                        save("digitando-$suffix")
                    } else {
                        onNodeWithTag("task-save").performClick()
                        waitForIdle()
                    }
                }
            }
        }
    }
}
