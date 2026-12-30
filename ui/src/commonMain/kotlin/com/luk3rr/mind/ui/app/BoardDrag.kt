/*
 * Filename: BoardDrag.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.luk3rr.mind.core.planning.LaneView
import com.luk3rr.mind.core.planning.TaskPlace
import com.luk3rr.mind.core.planning.TaskView

/** A place of a lane: how many of its other cards come before it. */
internal data class Slot(val laneUid: String, val index: Int)

/** Where a released card has to be written. */
internal data class Landing(val taskUid: String, val laneUid: String, val place: TaskPlace)

/** Where an element is on the window, even when it is scrolled out of sight. */
private fun LayoutCoordinates.place(): Rect = size.toSize().toRect().translate(positionInWindow())

/** Where a card is moved from: the lanes of its board. */
internal class CardMoves(val board: List<LaneView>, val drag: BoardDrag)

/**
 * A card being carried over a board: where the pointer holds it and where it would land. Positions are on the window.
 */
@Suppress("TooManyFunctions") // one small function per moment of a drag
internal class BoardDrag {
    private val laneAreas = mutableMapOf<String, Rect>()
    private val cardAreas = mutableMapOf<String, Rect>()

    /** The lanes of the board as they are written. */
    var lanes: List<LaneView> = emptyList()

    /**
     * For lists where the order is not chosen by hand: where the card would be in a lane, or `null` if that lane does
     * not take it. Without it, the pointer chooses the place.
     */
    var placed: ((TaskView, String) -> Int?)? = null

    /** Whether a lane shows none of its cards, so that the carried one goes to its end. */
    var folded: (String) -> Boolean = { false }

    /** The part of the board in sight, and where the carried card is drawn from. */
    var viewport: Rect = Rect.Zero
    var origin: Offset = Offset.Zero

    var task: TaskView? by mutableStateOf(null)
        private set

    var pointer: Offset by mutableStateOf(Offset.Zero)
        private set

    /** Where the card is held, from its top left corner. */
    var grip: Offset = Offset.Zero
        private set

    var size: IntSize by mutableStateOf(IntSize.Zero)
        private set

    /** The lane under the pointer. */
    var over: String? by mutableStateOf(null)
        private set

    /** The space opened for the card: under the pointer, or where it comes from. */
    var slot: Slot? by mutableStateOf(null)
        private set

    /** Where that space is, which is where a released card settles. */
    var gap: Offset by mutableStateOf(Offset.Zero)

    /** The card was let go and is on its way to the space. */
    var settling: Boolean by mutableStateOf(false)
        private set

    private var home: Slot? = null

    fun lane(uid: String): Modifier = Modifier.onGloballyPositioned { laneAreas[uid] = it.place() }

    fun card(uid: String): Modifier = Modifier.onGloballyPositioned { cardAreas[uid] = it.place() }

    fun cardAt(point: Offset): TaskView? {
        if (point !in viewport) return null
        return lanes.asSequence().flatMap { it.tasks }.firstOrNull { cardAreas[it.uid]?.contains(point) == true }
    }

    fun lift(carried: TaskView, at: Offset) {
        val area = cardAreas[carried.uid] ?: return
        val lane = lanes.firstOrNull { lane -> lane.tasks.any { it.uid == carried.uid } } ?: return
        grip = at - area.topLeft
        size = IntSize(area.width.toInt(), area.height.toInt())
        gap = area.topLeft
        pointer = at
        home = Slot(lane.uid, lane.tasks.indexOfFirst { it.uid == carried.uid })
        slot = home
        over = lane.uid
        settling = false
        task = carried
    }

    fun moveTo(at: Offset) {
        pointer = at
        retarget()
    }

    /** Finds the space under the pointer again, after the pointer or the board moved. */
    fun retarget() {
        val carried = task?.takeIf { !settling } ?: return
        val target = lanes.firstOrNull { it.uid == laneAt(pointer) }?.let { lane -> placeIn(carried, lane) }
        over = target?.laneUid
        slot = target ?: home
    }

    private fun placeIn(carried: TaskView, lane: LaneView): Slot? {
        val fixed = placed
        if (fixed != null) return fixed(carried, lane.uid)?.let { Slot(lane.uid, it) }
        if (folded(lane.uid)) return Slot(lane.uid, lane.tasks.count { it.uid != carried.uid })
        val before = lane.tasks.count { other ->
            other.uid != carried.uid && cardAreas[other.uid]?.let { it.center.y < pointer.y } == true
        }
        return Slot(lane.uid, before)
    }

    /** Drops what is known of a card that left the screen, so that it is not picked where it no longer is. */
    fun forget(uid: String) {
        cardAreas.remove(uid)
    }

    /** A lane takes the card down to the end of the tallest lane beside it, so that a short one is not missed. */
    private fun laneAt(point: Offset): String? {
        if (point !in viewport) return null
        val areas = lanes.mapNotNull { lane -> laneAreas[lane.uid]?.let { lane.uid to it } }
        return areas.firstOrNull { (_, area) ->
            val bottom = areas.filter { it.second.top == area.top }.maxOf { it.second.bottom }
            point.x >= area.left && point.x < area.right && point.y >= area.top && point.y < bottom
        }?.first
    }

    /** Lets the card go. A gesture that was not completed sends it back where it was. */
    fun release(completed: Boolean) {
        if (task == null || settling) return
        if (!completed) slot = home
        over = null
        settling = true
    }

    /** What has to be written for the card to stay where it settled; `null` when it did not change place. */
    fun landing(): Landing? {
        val carried = task ?: return null
        val target = slot?.takeIf { it != home } ?: return null
        val others = lanes.firstOrNull { it.uid == target.laneUid }?.tasks?.filter { it.uid != carried.uid }.orEmpty()
        val before = others.getOrNull(target.index - 1)
        // Where none is in sight, the lane may still have cards a filter hides: the carried one goes after them.
        val first = if (others.isEmpty()) TaskPlace.End else TaskPlace.Start
        return Landing(carried.uid, target.laneUid, before?.let { TaskPlace.After(it.uid) } ?: first)
    }

    fun clear() {
        task = null
        slot = null
        over = null
        home = null
        settling = false
    }
}
