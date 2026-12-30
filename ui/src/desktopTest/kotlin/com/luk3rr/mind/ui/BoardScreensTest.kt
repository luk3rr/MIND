/*
 * Filename: BoardScreensTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.planning.TaskPlace
import com.luk3rr.mind.ui.app.Section
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class BoardScreensTest {
    private var planning = ScriptedPlanning()

    private fun ComposeUiTest.openBoard(width: Int = 1100, writable: Boolean = true, task: String? = null) {
        planning = ScriptedPlanning("Álgebra" to null, "Biologia" to 5, writable = writable)
        task?.let { runBlocking { planning.createTask(TaskDraft("s0", "s0-l0", it)) } }
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.addTask(title: String) {
        press("board-new-task")
        onNodeWithTag("task-title").performTextInput(title)
        press("task-save")
    }

    private fun ComposeUiTest.assertTaskIn(lane: String, title: String) {
        onNode(hasText(title) and hasAnyAncestor(hasTestTag("lane-$lane")), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aTaskIsCreatedEditedAndDeletedWithConfirmation() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        assertTaskIn("s0-l0", "Funções")

        press("task-t0")
        onNodeWithTag("task-title").performTextReplacement("Funções inversas")
        press("task-lane")
        press("task-lane-1")
        press("task-save")
        assertTaskIn("s0-l1", "Funções inversas")

        press("task-t0")
        press("task-delete")
        press("task-delete-cancel")
        press("task-delete")
        press("task-delete-confirm")
        onNodeWithTag("task-t0").assertDoesNotExist()
    }

    @Test
    fun escClosesWhatIsOnTopOfTheBoardOneAtATime() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("task-t0")
        press("task-delete")
        escCloses("task-delete-confirm")
        onNodeWithTag("task-save").assertExists()
        escCloses("task-save")
        press("board-lanes")
        press("lane-delete-s0-l0")
        escCloses("lane-delete-confirm")
        escCloses("lane-close")
        onNodeWithTag("lane-s0-l0").assertExists()
    }

    @Test
    fun escClosesTheDialogOfThePrefix() = runComposeUiTest {
        openBoard()
        press("board-prefix")
        escCloses("prefix-cancel")
    }

    @Test
    fun thePrefixOfABoardPutsAnIdBeforeTheTitleOfItsCards() = runComposeUiTest {
        openBoard(task = "Funções")
        assertTaskIn("s0-l0", "Funções")

        press("board-prefix")
        onNodeWithTag("prefix-field").performTextInput("port")
        onNodeWithTag("prefix-effect").assertTextContains("1 card receberá PORT-1.")
        press("prefix-save")

        onNodeWithTag("board-prefix").assertTextContains("Prefixo: PORT")
        assertTaskIn("s0-l0", "[PORT-1] Funções")
    }

    @Test
    fun aTaskGoesToAnotherSubjectFromItsDialog() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("task-t0")
        press("task-subject")
        press("task-subject-1")
        press("task-save")

        onNodeWithTag("task-t0").assertDoesNotExist()
        press("band-s1")
        assertTaskIn("s1-l0", "Funções")
    }

    @Test
    fun aTaskMovesWithItsButton() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("move-t0")
        press("move-t0-s0-l2")

        assertTaskIn("s0-l2", "Funções")
    }

    @Test
    fun aTaskMovesByBeingDraggedWithTheMouse() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        val target = onNodeWithTag("lane-s0-l1").fetchSemanticsNode().boundsInRoot.center
        val card = onNodeWithTag("task-t0").fetchSemanticsNode().boundsInRoot.topLeft + Offset(10f, 10f)

        onNodeWithTag("task-t0").performMouseInput {
            moveTo(Offset(10f, 10f))
            press()
            moveBy((target - card) / 2f)
            moveBy((target - card) / 2f)
            release()
        }
        waitForIdle()

        assertTaskIn("s0-l1", "Funções")
        onNodeWithTag("task-dialog").assertDoesNotExist()
    }

    @Test
    fun aFoldedLaneStillTakesADraggedCardAtItsEnd() = runComposeUiTest {
        openBoard(task = "Ler")
        addTask("Resumir")
        press("move-t1")
        press("move-t1-s0-l1")
        press("fold-s0-l1")

        dragWithMouse("task-t0", bounds("lane-s0-l1").center)

        press("fold-s0-l1")
        assertTaskIn("s0-l1", "Ler")
        assertOrder("task-t1", "task-t0")
    }

    private fun ComposeUiTest.bounds(tag: String): Rect = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** Where [to] is, seen from the top left corner of the card [from]. */
    private fun ComposeUiTest.towards(from: String, to: Offset): Offset = to - bounds(from).topLeft

    private fun ComposeUiTest.dragWithMouse(card: String, to: Offset) {
        val end = towards(card, to)
        onNodeWithTag(card).performMouseInput {
            moveTo(Offset(10f, 10f))
            press()
            moveTo((Offset(10f, 10f) + end) / 2f)
            moveTo(end)
            release()
        }
        waitForIdle()
    }

    /** Puts a finger down and keeps it still for longer than a long press. */
    private fun ComposeUiTest.hold(at: Offset) {
        onRoot().performTouchInput { down(at) }
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    /** Where a node is, even when it is scrolled out of sight. */
    private fun ComposeUiTest.top(tag: String): Float = onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

    private fun ComposeUiTest.assertOrder(vararg cards: String) {
        val tops = cards.map { bounds(it).top }
        check(tops == tops.sorted()) { "cards out of order: $tops" }
    }

    @Test
    fun aCarriedCardFollowsThePointerAndOpensASpaceWhereItWillLand() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        val lane = bounds("lane-s0-l1")
        val start = bounds("task-t0").topLeft + Offset(10f, 10f)

        onRoot().performMouseInput {
            moveTo(start)
            press()
            moveTo(lane.center)
        }
        waitForIdle()

        val carried = bounds("carried-card")
        check((carried.center - lane.center).getDistance() < carried.width) { "the card is not at the pointer" }
        check(bounds("drag-gap").left >= lane.left) { "the space is not in the lane under the pointer" }
        onNodeWithTag("task-t0").assertDoesNotExist()
        check(planning.placed.isEmpty())

        onRoot().performMouseInput { release() }
        waitForIdle()

        onNodeWithTag("carried-card").assertDoesNotExist()
        onNodeWithTag("drag-gap").assertDoesNotExist()
        assertTaskIn("s0-l1", "Funções")
    }

    @Test
    fun aTaskIsReorderedInItsLane() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        addTask("Limites")
        addTask("Séries")

        dragWithMouse("task-t2", bounds("task-t0").center - Offset(0f, 5f))
        assertOrder("task-t2", "task-t0", "task-t1")

        dragWithMouse("task-t2", bounds("task-t1").center + Offset(0f, 5f))
        assertOrder("task-t0", "task-t1", "task-t2")
        check(planning.placed == listOf("t2" to TaskPlace.Start, "t2" to TaskPlace.After("t1"))) { planning.placed }
    }

    @Test
    fun aCardLetGoOutsideALaneGoesBack() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        addTask("Limites")

        dragWithMouse("task-t0", bounds("board-new-task").center)

        assertOrder("task-t0", "task-t1")
        assertTaskIn("s0-l0", "Funções")
        onNodeWithTag("carried-card").assertDoesNotExist()
        check(planning.placed.isEmpty()) { planning.placed }
    }

    @Test
    fun aCardLetGoBelowAShortLaneLandsInIt() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        addTask("Limites")
        val below = Offset(bounds("lane-s0-l1").center.x, bounds("lane-s0-l0").bottom - 5f)
        check(below.y > bounds("lane-s0-l1").bottom) { "the lane beside is not shorter" }

        dragWithMouse("task-t0", below)

        assertTaskIn("s0-l1", "Funções")
    }

    @Test
    fun aFingerDragsATaskAfterHoldingIt() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        val start = bounds("task-t0").topLeft + Offset(10f, 10f)
        val target = bounds("lane-s0-l2").center
        hold(start)
        onRoot().performTouchInput {
            moveTo(target)
            up()
        }
        waitForIdle()

        assertTaskIn("s0-l2", "Funções")
        onNodeWithTag("task-dialog").assertDoesNotExist()
    }

    @Test
    fun theBoardScrollsWhileACardIsHeldAtItsEdge() = runComposeUiTest {
        openBoard(width = 480)
        repeat(8) { addTask("Tarefa $it") }
        onNodeWithTag("task-t0").performScrollTo()
        waitForIdle()
        val start = bounds("task-t0").topLeft + Offset(10f, 10f)
        val board = bounds("board-s0")
        val before = top("lane-s0-l1")

        mainClock.autoAdvance = false
        onRoot().performMouseInput {
            moveTo(start)
            press()
            moveTo(Offset(start.x, board.bottom - 4f))
        }
        mainClock.advanceTimeBy(1_000)

        check(top("lane-s0-l1") < before) { "the board did not scroll" }
        onRoot().performMouseInput { release() }
        mainClock.autoAdvance = true
        waitForIdle()
    }

    @Test
    fun aFingerDoesNotDragATask() = runComposeUiTest {
        openBoard()
        addTask("Funções")

        onNodeWithTag("task-t0").performTouchInput {
            down(Offset(10f, 10f))
            moveBy(Offset(300f, 0f))
            up()
        }
        waitForIdle()

        assertTaskIn("s0-l0", "Funções")
    }

    @Test
    fun enterAddsALaneAndSavesThePrefix() = runComposeUiTest {
        openBoard(task = "Funções")
        press("board-lanes")
        onNodeWithTag("lane-title").performTextInput("Revisando")
        onNodeWithTag("lane-title").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithTag("lane-name-s0-l3").assertTextContains("Revisando")
        press("lane-close")

        press("board-prefix")
        onNodeWithTag("prefix-field").performTextInput("port")
        onNodeWithTag("prefix-field").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithTag("prefix-field").assertDoesNotExist()
    }

    @Test
    fun lanesAreAddedRenamedReorderedAndDeletedWithADestination() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        press("board-lanes")
        onNodeWithTag("lane-title").performTextInput("Revisando")
        press("lane-add")
        press("lane-state-s0-l3")
        press("lane-state-s0-l3-1")
        press("lane-up-s0-l3")
        onNodeWithTag("lane-name-s0-l0").performTextReplacement("Fila")
        press("lane-destination")
        press("lane-destination-1")
        press("lane-delete-s0-l0")
        onNodeWithTag("lane-delete-text").assertTextContains("A tarefa dela vai para Fazendo.")
        press("lane-delete-confirm")
        press("lane-close")

        onNodeWithTag("lane-s0-l0").assertDoesNotExist()
        onNodeWithTag("lane-s0-l3").assertIsDisplayed()
        assertTaskIn("s0-l1", "Funções")
    }

    @Test
    fun aLaneNameThatIsRefusedKeepsTheDialogOpen() = runComposeUiTest {
        openBoard()
        press("board-lanes")
        onNodeWithTag("lane-name-s0-l0").performTextReplacement(" ")
        press("lane-close")

        onNodeWithTag("lane-problem").assertTextContains("Dê um nome à raia.")
        onNodeWithTag("lane-dialog").assertExists()
    }

    @Test
    fun onANarrowScreenTheLanesStack() = runComposeUiTest {
        openBoard(width = 480)

        val first = onNodeWithTag("lane-s0-l0").fetchSemanticsNode().boundsInRoot
        val second = onNodeWithTag("lane-s0-l1").fetchSemanticsNode().boundsInRoot
        check(second.top >= first.bottom && second.left == first.left) { "the lanes are side by side" }
    }

    private fun ComposeUiTest.addLanes(count: Int) {
        press("board-lanes")
        repeat(count) {
            onNodeWithTag("lane-title").performTextInput("Raia $it")
            press("lane-add")
        }
        press("lane-close")
    }

    @Test
    fun theLanesShareTheWidthOfTheBoard() = runDesktopComposeUiTest(width = 1400, height = 900) {
        openBoard(width = 1400)

        val lanes = (0..2).map { bounds("lane-s0-l$it") }
        val used = lanes.last().right - lanes.first().left
        check(used > bounds("board-s0").width - 3f) { "the lanes leave room unused: $lanes" }
        onNodeWithTag("board-scrollbar").assertDoesNotExist()
    }

    @Test
    fun aLaneIsNotStretchedPastItsMostWidth() = runDesktopComposeUiTest(width = 2400, height = 900) {
        openBoard(width = 2400)

        val lane = bounds("lane-s0-l0")
        check(lane.width == with(density) { 440.dp.toPx() }) { "a lane of ${lane.width}px" }
    }

    @Test
    fun lanesThatDoNotFitScrollAcrossInOneRow() = runComposeUiTest {
        openBoard()
        addLanes(3)

        val first = bounds("lane-s0-l0")
        check(first.width == with(density) { 260.dp.toPx() }) { "a lane of ${first.width}px" }
        check(top("lane-s0-l5") == top("lane-s0-l0")) { "the lanes wrapped" }
        onNodeWithTag("board-scrollbar").assertExists()
        onNodeWithTag("lane-s0-l5").performScrollTo()
        onNodeWithTag("lane-s0-l5").assertIsDisplayed()
    }

    @Test
    fun aCardHeldAtTheSideScrollsToALaneOutOfSight() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        addLanes(3)
        val start = bounds("task-t0").topLeft + Offset(10f, 10f)
        val board = bounds("board-s0")
        val before = onNodeWithTag("lane-s0-l5").fetchSemanticsNode().positionInRoot.x

        mainClock.autoAdvance = false
        onRoot().performMouseInput {
            moveTo(start)
            press()
            moveTo(Offset(board.right - 4f, start.y))
        }
        mainClock.advanceTimeBy(3_000)
        check(onNodeWithTag("lane-s0-l5").fetchSemanticsNode().positionInRoot.x < before) { "no scroll across" }
        onRoot().performMouseInput { release() }
        mainClock.autoAdvance = true
        waitForIdle()

        assertTaskIn("s0-l5", "Funções")
    }

    @Test
    fun aReadOnlyBoardOffersNoChange() = runComposeUiTest {
        openBoard(writable = false)

        onNodeWithTag("board-new-task").assertIsNotEnabled()
        onNodeWithTag("board-lanes").assertIsNotEnabled()
        onNodeWithTag("lane-add-s0-l0").assertIsNotEnabled()
    }

    @Test
    fun aReadOnlyBoardDoesNotCarryCards() = runComposeUiTest {
        openBoard(writable = false, task = "Funções")

        dragWithMouse("task-t0", bounds("lane-s0-l1").center)

        check(planning.placed.isEmpty()) { planning.placed }
    }

    @Test
    fun theRightButtonOpensWhereATaskMayGoAndALongTouchDoesNot() = runComposeUiTest {
        openBoard()
        addTask("Funções")
        onNodeWithTag("task-t0").performTouchInput { longClick() }
        waitForIdle()
        onNodeWithTag("move-t0-s0-l2").assertDoesNotExist()
        // The long touch lifts the card; letting it go in place leaves it where it was.
        assertTaskIn("s0-l0", "Funções")

        onNodeWithTag("task-t0").performMouseInput { rightClick() }
        waitForIdle()
        press("move-t0-s0-l2")
        assertTaskIn("s0-l2", "Funções")
    }

    /** Three cards in the first lane: the middle one is a question, the others are theory. */
    private fun ComposeUiTest.openMarkedBoard(width: Int = 1100) {
        planning = ScriptedPlanning("Álgebra" to null, "Biologia" to 5)
        runBlocking {
            planning.createTask(TaskDraft("s0", "s0-l0", "Funções", markers = setOf("m0")))
            planning.createTask(TaskDraft("s0", "s0-l0", "Limites", markers = setOf("m1")))
            planning.createTask(TaskDraft("s0", "s0-l0", "Domínio", markers = setOf("m0", "m1"), tags = listOf("base")))
        }
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
    }

    private fun ComposeUiTest.pick(filter: String, index: Int) {
        val chooser = if (filter.startsWith("plan-")) filter else "filter-$filter"
        press(chooser)
        press("$chooser-$index")
    }

    @Test
    fun theBoardFiltersByCategoryWithTheOtherFiltersAndClearsThem() = runComposeUiTest {
        openMarkedBoard()
        onNodeWithTag("filter-subject").assertDoesNotExist()
        onNodeWithTag("filter-lane").assertDoesNotExist()
        onNodeWithTag("filter-clear").assertIsNotEnabled()

        pick("marker", 2)
        onNodeWithTag("task-t0").assertDoesNotExist()
        onNodeWithTag("task-t1").assertExists()
        onNodeWithTag("task-t2").assertExists()
        onNodeWithTag("lane-count-s0-l0").assertTextContains("2")
        pick("tag", 1)
        onNodeWithTag("task-t1").assertDoesNotExist()
        onNodeWithTag("lane-count-s0-l0").assertTextContains("1")

        press("filter-clear")
        onNodeWithTag("lane-count-s0-l0").assertTextContains("3")
        onNodeWithTag("plan-search").performTextInput("limi")
        waitForIdle()
        onNodeWithTag("lane-count-s0-l0").assertTextContains("1")
    }

    @Test
    fun aCategoryChosenOnTheBoardHoldsInTheOtherScreensAndKeepsTheirFilters() = runComposeUiTest {
        openMarkedBoard()
        press("board-back")
        pick("subject", 1)
        press("band-s0")

        pick("marker", 1)
        press("board-back")

        onNodeWithTag("subject-s1").assertDoesNotExist()
        onNodeWithTag("task-t1").assertDoesNotExist()
        goTo(Section.TAREFAS)
        waitForIdle()
        onNodeWithTag("tasks-count").assertTextContains("2 de 3")
    }

    @Test
    fun aNarrowBoardKeepsItsFiltersBehindAButton() = runComposeUiTest {
        openMarkedBoard(width = 400)
        onNodeWithTag("filter-marker").assertDoesNotExist()
        press("filters-toggle")
        pick("marker", 2)
        onNodeWithTag("filters-toggle").assertTextContains("Filtros (1)", substring = true)
        onNodeWithTag("task-t0").assertDoesNotExist()
    }

    @Test
    fun aCardDraggedOnAFilteredBoardLandsAmongTheCardsInSight() = runComposeUiTest {
        openMarkedBoard()
        pick("marker", 1)

        dragWithMouse("task-t0", bounds("task-t2").bottomCenter - Offset(0f, 2f))

        check(planning.placed == listOf("t0" to TaskPlace.After("t2"))) { planning.placed }
        // The lane only has cards out of sight: the carried one goes after them.
        press("filter-clear")
        pick("marker", 2)
        dragWithMouse("task-t1", bounds("lane-s0-l1").center)
        check(planning.placed.last() == "t1" to TaskPlace.End) { planning.placed }
    }

    /** Three cards in the first lane, in an order by hand that is neither the one of the due dates nor of creation. */
    private fun ComposeUiTest.openDatedBoard(width: Int = 1100) {
        planning = ScriptedPlanning("Álgebra" to null)
        runBlocking {
            planning.createTask(TaskDraft("s0", "s0-l0", "Funções", due = "2026-03-01"))
            planning.createTask(TaskDraft("s0", "s0-l0", "Limites"))
            planning.createTask(TaskDraft("s0", "s0-l0", "Domínio", due = "2026-02-01"))
            planning.createTask(TaskDraft("s0", "s0-l1", "Séries", due = "2026-02-15"))
        }
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width)
        goTo(Section.PLANO)
        waitForIdle()
        press("band-s0")
    }

    @Test
    fun theCardsAreSortedByDateAndGoBackToTheManualOrder() = runComposeUiTest {
        openDatedBoard()

        pick("plan-sort", 1)
        assertOrder("task-t2", "task-t0", "task-t1")
        onNodeWithTag("filter-clear").assertIsNotEnabled()
        pick("plan-sort", 3)
        assertOrder("task-t2", "task-t1", "task-t0")
        pick("plan-sort", 0)
        assertOrder("task-t0", "task-t1", "task-t2")
    }

    @Test
    fun aCardDraggedOnASortedBoardOnlyChangesLane() = runComposeUiTest {
        openDatedBoard()
        pick("plan-sort", 1)

        dragWithMouse("task-t2", bounds("task-t1").bottomCenter - Offset(0f, 2f))
        assertOrder("task-t2", "task-t0", "task-t1")
        check(planning.placed.isEmpty()) { planning.placed }

        dragWithMouse("task-t0", bounds("lane-s0-l1").center)
        assertTaskIn("s0-l1", "Funções")
        assertOrder("task-t3", "task-t0")
        check(planning.placed.isEmpty()) { planning.placed }
    }

    @Test
    fun aNarrowScreenShowsTheOrderInUseWithTheFiltersClosed() = runComposeUiTest {
        openDatedBoard(width = 400)
        onNodeWithTag("plan-sort").assertDoesNotExist()
        press("filters-toggle")
        pick("plan-sort", 1)

        press("filters-toggle")

        onNodeWithTag("plan-sort").assertExists()
    }
}
