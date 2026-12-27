/*
 * Filename: ButtonScaleTest.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.TextSize
import kotlin.test.Test
import kotlin.test.assertEquals

private const val HEIGHT = 1800

/** A window or tablet, the size of the letters chosen in the app, and the letters and density of the system. */
private data class Scale(val width: Int, val text: TextSize, val font: Float, val density: Float = 1f)

private val SCALES = listOf(
    Scale(360, TextSize.LARGE, 1.3f),
    Scale(600, TextSize.COMPACT, 0.85f),
    Scale(600, TextSize.NORMAL, 1f),
    Scale(600, TextSize.LARGE, 1.3f),
    Scale(800, TextSize.LARGE, 1.5f),
    Scale(1000, TextSize.LARGE, 1.3f),
    Scale(1200, TextSize.NORMAL, 1f, density = 1.5f),
)

/** The buttons that open the dialogs looked at, by the screen they are on. */
private val DIALOGS = mapOf(
    Section.PLANO to listOf("plan-new-subject"),
    Section.TAREFAS to listOf("tasks-new"),
    Section.ITENS to listOf("novo-open", "import-open"),
    Section.PRATICAR to listOf("practice-settings"),
    Section.TEMPO to listOf("time-settings-open"),
)

private class Chosen(private val text: TextSize) : SessionMemory {
    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit

    override fun preference(key: String): String? = text.name.takeIf { key == "text-size" }

    override fun savePreference(key: String, value: String?) = Unit
}

private fun item(id: Int) = ItemInfo(
    id, "card", "qa", "O que é a mitocôndria? $id", "verso", "approved", 1, "Células", 7, "Biologia celular", false,
    "2026-03-10T15:00:00.000Z", "manual", "Biologia celular", 3, false,
)

/** No label of anything that is pressed loses a word or a letter, whatever the size of the letters and the screen. */
@OptIn(ExperimentalTestApi::class)
class ButtonScaleTest {
    private fun core() = ScriptedCore(
        ScriptedStudy(cards(1, 2)),
        library = ScriptedLibrary(mutableListOf(material(1, "Limites e continuidade"), material(2, "Derivadas"))),
        planning = ScriptedPlanning("Matemática" to 1, "Português" to null),
    ).apply { catalog = listOf(item(1), item(2)) }

    private fun ComposeUiTest.labels(): List<SemanticsNode> = onAllNodes(
        SemanticsMatcher("text of something pressed") { node ->
            SemanticsActions.GetTextLayoutResult in node.config &&
                // A row of a table is pressed too, but it has no role: its texts are data, not the label of a button.
                generateSequence(node) { it.parent }
                    .firstOrNull { SemanticsActions.OnClick in it.config }
                    ?.config?.getOrNull(SemanticsProperties.Role) != null
        },
        useUnmergedTree = true,
    ).fetchSemanticsNodes()

    private fun layoutOfText(node: SemanticsNode): TextLayoutResult? {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        // A name of more than one line that ends in an ellipsis is content, not the label of an action.
        return layouts.firstOrNull()?.takeUnless {
            val input = it.layoutInput
            input.maxLines in 2 until Int.MAX_VALUE && input.overflow == TextOverflow.Ellipsis
        }
    }

    private fun breaksAWord(layout: TextLayoutResult, text: String) = (0 until layout.lineCount - 1).any { line ->
        val end = layout.getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }

    /** Whether a parent leaves part of it out; what a row slides sideways is only out of sight until it is slid to. */
    private fun isCutByItsPlace(node: SemanticsNode): Boolean {
        val slides = generateSequence(node) { it.parent }
            .any { SemanticsProperties.HorizontalScrollAxisRange in it.config }
        val seen = node.boundsInRoot.width
        return !slides && seen > 0 && seen + 1 < node.size.width
    }

    private fun faultOf(node: SemanticsNode): String? {
        val layout = layoutOfText(node) ?: return null
        val text = layout.layoutInput.text.text
        val lines = layout.lineCount
        return when {
            breaksAWord(layout, text) -> "broken word"
            (0 until lines).any { layout.isLineEllipsized(it) } -> "ellipsis"
            layout.getLineEnd(lines - 1, visibleEnd = true) < text.trimEnd().length -> "lost words"
            layout.size.height > node.size.height + 1 -> "cut in height"
            isCutByItsPlace(node) -> "cut by its place"
            else -> null
        }?.let { "$it: '$text'" }
    }

    @Test
    fun noLabelOfAButtonIsBrokenOrCutAtAnyScale() {
        val faults = sortedSetOf<String>()
        SCALES.forEach { scale ->
            runDesktopComposeUiTest(scale.width, HEIGHT) {
                show(
                    core(),
                    width = scale.width,
                    memory = Chosen(scale.text),
                    density = Density(scale.density, scale.font),
                )
                Section.entries.forEach { section ->
                    if (runCatching { goTo(section) }.isSuccess) {
                        waitForIdle()
                        labels().mapNotNull(::faultOf).forEach { faults += "$section $scale $it" }
                        DIALOGS[section]?.forEach { opener ->
                            if (onAllNodes(hasTestTag(opener)).fetchSemanticsNodes().isNotEmpty()) {
                                onAllNodes(hasTestTag(opener))[0].performSemanticsAction(SemanticsActions.OnClick)
                                waitForIdle()
                                labels().mapNotNull(::faultOf).forEach { faults += "$section $scale $it" }
                                with(shownBack) { press() }
                                waitForIdle()
                            }
                        }
                    }
                }
            }
        }
        assertEquals("", faults.joinToString("\n"))
    }

    /** The screens of a new installation: the welcome, the connection and the list without workspaces. */
    @Test
    fun noLabelOfTheFirstRunIsBrokenOrCutAtAnyScale() {
        val faults = sortedSetOf<String>()
        SCALES.forEach { scale ->
            runDesktopComposeUiTest(scale.width, HEIGHT) {
                val core = ScriptedCore(
                    ScriptedStudy(cards(1)),
                    workspaces = ScriptedWorkspaces(mutableListOf()),
                    dataFolder = ScriptedDataFolder(empty = true),
                )
                val sync = ScriptedSync(status(enabled = false, devices = emptyList()))
                // Not through `show`: a new installation has no folder to open by hand.
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(scale.density, scale.font)) {
                        Box(Modifier.width(scale.width.dp).fillMaxHeight()) {
                            MindApp(
                                { core },
                                "/data",
                                { NOW },
                                { 0 },
                                openSync = { _, _ -> sync },
                                scanQr = { null },
                                memory = Chosen(scale.text),
                            )
                        }
                    }
                }
                listOf("welcome-sync", "back-from-devices", "").forEach { next ->
                    waitForIdle()
                    labels().mapNotNull(::faultOf).forEach { faults += "$scale $it" }
                    if (next.isNotEmpty()) {
                        onAllNodes(hasTestTag(next))[0].performSemanticsAction(SemanticsActions.OnClick)
                    }
                }
            }
        }
        assertEquals("", faults.joinToString("\n"))
    }
}
