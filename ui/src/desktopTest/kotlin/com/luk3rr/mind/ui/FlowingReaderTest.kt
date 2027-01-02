/*
 * Filename: FlowingReaderTest.kt
 * Created on: December 31, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.acervo.BookArrangement
import com.luk3rr.mind.core.contract.LayoutLine
import com.luk3rr.mind.core.contract.OutlineEntry
import com.luk3rr.mind.core.contract.PageImage
import com.luk3rr.mind.core.contract.PageLayout
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderHit
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.ReaderLocation
import com.luk3rr.mind.core.contract.ReaderOutline
import com.luk3rr.mind.core.contract.ReaderSearch
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.reader.ReflowSpec
import com.luk3rr.mind.ui.app.NovoItemModel
import com.luk3rr.mind.ui.app.ReaderModel
import com.luk3rr.mind.ui.app.ReaderScreen
import com.luk3rr.mind.ui.app.ReaderSource
import com.luk3rr.mind.ui.app.ReaderTarget
import com.luk3rr.mind.ui.app.ReadingMode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A flowing book of ten pages, or twenty with a larger letter, which notes what the reader asks of it. */
private class FlowingSource : ReaderSource {
    val asked = mutableListOf<Pair<ReflowSpec, Int?>>()
    val saved = mutableListOf<Int>()

    override val canGenerate = false
    override val opensOriginals = false
    override val flowing = true

    override suspend fun info() = Result.Ok(ReaderInfo("Livro", 0, emptyList(), null))

    override suspend fun arrange(spec: ReflowSpec, from: Int?): Result<BookArrangement> {
        asked += spec to from
        val count = if (spec.em > 16) 20 else 10
        val pages = List(count) { PageSize(spec.width, spec.height) }
        val page = from ?: 3
        return Result.Ok(BookArrangement(ReaderInfo("Livro", count, pages, page), page))
    }

    override suspend fun outline() = Result.Ok(ReaderOutline(listOf(OutlineEntry("Parte um", 1, 0))))

    override suspend fun page(number: Int, scale: Double) = Result.Ok(PageImage(ByteArray(0), 1, 1))

    override suspend fun layout(number: Int): Result<PageLayout> {
        val text = "the quiet harbour"
        val line = LayoutLine(text, List(text.length + 1) { 20.0 + it * 10.0 }, 40.0, 16.0)
        return Result.Ok(PageLayout(asked.last().first.width, asked.last().first.height, listOf(line), false))
    }

    override suspend fun search(text: String): Result<ReaderSearch> {
        // Each layout puts the text on another page.
        val page = asked.size + 1
        return Result.Ok(ReaderSearch(listOf(ReaderHit(page, emptyList())), false))
    }

    override suspend fun locate(page: Int, quote: String) = Result.Ok(ReaderLocation(emptyList()))

    override suspend fun savePosition(page: Int, zoom: Float?, continuous: Boolean) {
        saved += page
    }
}

@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class FlowingReaderTest {
    private val source = FlowingSource()
    private val core = ScriptedCore(ScriptedStudy(cards(1)))
    private val memory = Prefs()
    private val model = ReaderModel(core, 0, ReaderTarget(0), ReadingMode(memory), source)

    private fun ComposeUiTest.read() {
        setContent {
            Box(Modifier.size(1000.dp, 700.dp)) {
                ReaderScreen(model, NovoItemModel(core, 0), canWrite = true, keyboardHints = false)
            }
        }
        waitUntil(timeoutMillis = 5_000) { model.info != null }
        waitForIdle()
    }

    @Test
    fun theBookIsLaidOutForTheWindowAndShowsWhereThePersonIs() = runComposeUiTest {
        read()
        val (spec, from) = source.asked.first()
        assertEquals(null, from)
        assertTrue(spec.width <= 720 && spec.height < 700, "$spec")
        onNodeWithTag("reader-position").assertTextEquals("30% · Parte um · p. 3 de 10 nesta tela")
        onNodeWithTag("reader-zoom").assertDoesNotExist()
        onNodeWithTag("reader-write").assertDoesNotExist()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        assertEquals(listOf(3), source.saved.distinct())
    }

    @Test
    fun theMenuOfTheReadingModeNamesTheBook() = runComposeUiTest {
        read()
        onNodeWithTag("reading-title").assertDoesNotExist()
        onNodeWithTag("reading-enter").performClick()
        onNodeWithTag("reader-area").performTouchInput { click(center) }
        waitForIdle()
        onNodeWithTag("reading-title").assertIsDisplayed().assertTextEquals("Livro")
    }

    @Test
    fun aLargerLetterLaysTheBookOutAgainFromThePageOnScreenAndIsKept() = runComposeUiTest {
        read()
        onNodeWithTag("reader-letters").performClick()
        onNodeWithTag("reader-letter-larger").assertIsDisplayed().performClick()
        waitUntil(timeoutMillis = 5_000) { model.total == 20 }
        val (spec, from) = source.asked.last()
        assertEquals(18.0 to 3, spec.em to from)
        assertEquals("18", memory.chosen["book-letter"])
    }

    @Test
    fun theShortcutsAndTheWheelOfTheZoomChangeTheLetter() = runComposeUiTest {
        read()
        fun ctrl(key: Key) = onNodeWithTag("reader").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(key) } }
        ctrl(Key.Equals)
        ctrl(Key.Equals)
        assertEquals(20, model.letters.letter)
        ctrl(Key.Minus)
        assertEquals(18, model.letters.letter)
        ctrl(Key.Zero)
        assertEquals(16, model.letters.letter)
        (this as SkikoComposeUiTest).scene.sendPointerEvent(
            PointerEventType.Scroll,
            onNodeWithTag("reader-area").fetchSemanticsNode().boundsInRoot.center,
            scrollDelta = Offset(0f, -1f),
            keyboardModifiers = PointerKeyboardModifiers(isCtrlPressed = true),
        )
        waitForIdle()
        assertEquals(18, model.letters.letter)
        waitUntil(timeoutMillis = 5_000) { model.total == 20 }
    }

    @Test
    fun twoFingersChangeTheLetterAndADoubleTapLeavesIt() = runComposeUiTest {
        read()
        onNodeWithTag("reader-area").performTouchInput {
            pinch(
                center - Offset(100f, 0f),
                center - Offset(200f, 0f),
                center + Offset(100f, 0f),
                center + Offset(200f, 0f),
            )
        }
        waitForIdle()
        assertEquals(28, model.letters.letter)
        waitUntil(timeoutMillis = 5_000) { model.total == 20 }
        onNodeWithTag("reader-area").performTouchInput { doubleClick(center) }
        waitForIdle()
        assertEquals(28, model.letters.letter)
    }

    @Test
    fun aWordHeldIsSelectedToBeCopiedUntilTheBookIsLaidOutAgain() = runComposeUiTest {
        read()
        val scale = onNodeWithTag("reader-page-3").fetchSemanticsNode().size.width / source.asked.last().first.width
        onNodeWithTag("reader-page-3").performTouchInput {
            longClick(Offset((150 * scale).toFloat(), (48 * scale).toFloat()))
        }
        waitUntil(timeoutMillis = 5_000) { model.selection.passage != null }
        assertEquals("harbour", model.selection.passage?.text)
        onNodeWithTag("selection-copy").assertIsDisplayed()
        onNodeWithTag("selection-card").assertDoesNotExist()
        onNodeWithTag("selection-cut").assertDoesNotExist()
        model.letters.resize(20)
        waitUntil(timeoutMillis = 5_000) { model.total == 20 }
        waitForIdle()
        assertEquals(null, model.selection.passage)
    }

    @Test
    fun theResultsOfASearchSurviveANewLayout() = runComposeUiTest {
        read()
        model.type("harbour")
        runOnIdle { runBlocking { model.search() } }
        waitForIdle()
        model.letters.resize(20)
        waitUntil(timeoutMillis = 5_000) { model.total == 20 }
        waitForIdle()
        assertEquals(asked(), model.found?.hits?.single()?.page)
    }

    private fun asked() = source.asked.size + 1
}
