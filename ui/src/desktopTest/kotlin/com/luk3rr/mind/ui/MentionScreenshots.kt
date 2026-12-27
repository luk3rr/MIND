/*
 * Filename: MentionScreenshots.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.mentions.Mention
import com.luk3rr.mind.core.mentions.MentionIndex
import com.luk3rr.mind.core.mentions.MentionKind
import com.luk3rr.mind.core.mentions.MentionRef
import com.luk3rr.mind.core.mentions.MentionSyntax
import com.luk3rr.mind.core.mentions.MentionTarget
import com.luk3rr.mind.core.mentions.MentionsApi
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.ThemeChoice
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

private class Themed(private val dark: Boolean) : SessionMemory {
    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? =
        if (key == "theme") (if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT).name else null
}

/** Pictures of the mentions in a card; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class MentionScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private val guide = MentionTarget(
        MentionKind.MATERIAL,
        "m1",
        "Guia de crase",
        "Português",
        workspaceUid = "w",
        workspaceId = 1,
        materialId = 1,
        materialKind = "pdf",
    )

    private val mentions = object : MentionsApi {
        override suspend fun index() = Result.Ok(
            MentionIndex(
                listOf(
                    guide,
                    MentionTarget(MentionKind.CARD, "c", "PORT-7 Exercícios de crase", "Português"),
                    MentionTarget(MentionKind.BOOK, "b", "Gramática: crase e regência", "Acervo"),
                ),
            ),
        )
    }

    private val text = "Ler antes da aula: " +
        MentionSyntax.markdown(Mention(checkNotNull(guide.ref), "x")) + "\n\n- [ ] fazer " +
        MentionSyntax.markdown(Mention(MentionRef(MentionKind.CARD, "c"), "x")) + "\n\n" +
        MentionSyntax.markdown(Mention(MentionRef(MentionKind.BOOK, "gone"), "Livro antigo")) +
        " e um texto longo o bastante para que a linha quebre depois de uma menção dentro do parágrafo."

    private fun ComposeUiTest.save(name: String) {
        waitForIdle()
        val roots = onAllNodes(isRoot())
        val last = roots.fetchSemanticsNodes().size - 1
        ImageIO.write(roots[last].captureToImage().toAwtImage(), "png", File(folder.also { it?.mkdirs() }, "$name.png"))
    }

    @Test
    fun screens() {
        if (folder == null) return
        for ((suffix, dark) in listOf("escuro" to true, "claro" to false)) {
            runComposeUiTest {
                val planning = ScriptedPlanning("Português" to null)
                runBlocking { planning.createTask(TaskDraft("s0", "s0-l0", "um", description = text)) }
                show(
                    ScriptedCore(ScriptedStudy(cards(1)), planning = planning, mentions = mentions),
                    width = 1100,
                    memory = Themed(dark),
                )
                goTo(Section.PLANO)
                waitForIdle()
                onNodeWithTag("band-s0").performClick()
                onNodeWithTag("task-t0").performClick()
                waitForIdle()
                save("renderizado-$suffix")
                onNode(
                    hasText("@Guia de crase", substring = true) and
                        hasAnyAncestor(hasTestTag("task-description-rendered")),
                    true,
                ).performTouchInput { click(topLeft + percentOffset(0.3f, 0.08f)) }
                save("menu-$suffix")
            }
            runComposeUiTest {
                show(
                    ScriptedCore(
                        ScriptedStudy(cards(1)),
                        planning = ScriptedPlanning("Português" to null),
                        mentions = mentions,
                    ),
                    width = 1100,
                    memory = Themed(dark),
                )
                goTo(Section.PLANO)
                waitForIdle()
                onNodeWithTag("band-s0").performClick()
                onNodeWithTag("board-new-task").performClick()
                onNodeWithTag("task-description").performScrollTo().performTextInput("$text\nVer @cra")
                save("lista-$suffix")
            }
        }
    }
}
