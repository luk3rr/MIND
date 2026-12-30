/*
 * Filename: NameTipTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

private const val LONG = "1. Apresentação da disciplina de Probabilidade e Estatística"
private const val SHORT = "Aula 1"

@OptIn(ExperimentalTestApi::class)
class NameTipTest {
    private var clicks = 0

    private fun ComposeUiTest.show(name: String, menu: List<MenuAction>? = null) {
        setContent {
            MaterialTheme {
                val tip = @androidx.compose.runtime.Composable {
                    val cut = rememberCutText(name)
                    NameTip(name, cut) {
                        Text(
                            name,
                            Modifier.width(120.dp).clickable { clicks++ }.testTag("name"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = cut::read,
                        )
                    }
                }
                if (menu == null) tip() else ContextMenuArea(actions = menu) { tip() }
            }
        }
    }

    private fun ComposeUiTest.tips() = onAllNodesWithTag(NAME_TIP_TAG).fetchSemanticsNodes().size

    private fun ComposeUiTest.rest() {
        onNodeWithTag("name").performMouseInput { enter(center) }
        mainClock.advanceTimeBy(TIP_DELAY_MS + 100)
        waitForIdle()
    }

    @Test
    fun aCutNameShowsInFullOnceThePointerRests() = runComposeUiTest {
        show(LONG)
        onNodeWithTag("name").performMouseInput { enter(center) }
        mainClock.advanceTimeBy(TIP_DELAY_MS / 2)
        assertEquals(0, tips())
        mainClock.advanceTimeBy(TIP_DELAY_MS)
        waitForIdle()
        onNodeWithTag(NAME_TIP_TAG).onChild().assertTextEquals(LONG)
        onNodeWithTag("name").performMouseInput { exit() }
        waitForIdle()
        assertEquals(0, tips())
    }

    @Test
    fun aNameThatFitsHasNoTip() = runComposeUiTest {
        show(SHORT)
        rest()
        assertEquals(0, tips())
    }

    @Test
    fun aClickHidesTheTipAndStillClicks() = runComposeUiTest {
        show(LONG)
        rest()
        onNodeWithTag("name").performMouseInput { click() }
        mainClock.advanceTimeBy(TIP_DELAY_MS * 2)
        waitForIdle()
        assertEquals(0, tips())
        assertEquals(1, clicks)
    }

    @Test
    fun aLongTouchShowsTheTipWithoutClicking() = runComposeUiTest {
        show(LONG)
        onNodeWithTag("name").performTouchInput { longClick() }
        waitForIdle()
        assertEquals(1, tips())
        assertEquals(0, clicks)
    }

    @Test
    fun underAContextMenuALongTouchOpensItHeadedByTheName() = runComposeUiTest {
        show(LONG, listOf(MenuAction("Fechar", "close") {}))
        onNodeWithTag("name").performTouchInput { longClick() }
        waitForIdle()
        onNodeWithTag("menu-name").assertTextEquals(LONG)
        assertEquals(0, tips())
        assertEquals(0, clicks)
    }
}
