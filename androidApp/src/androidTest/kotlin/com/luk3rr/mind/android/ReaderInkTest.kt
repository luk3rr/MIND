/*
 * Filename: ReaderInkTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderInkTest {
    @get:Rule
    val rule = createAndroidComposeRule<ReaderActivity>()

    private fun findInk(view: View): InkPageView? = when {
        view is InkPageView -> view
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findInk(view.getChildAt(it)) }
        else -> null
    }

    private fun ink(): InkPageView {
        rule.waitUntil(WAIT_MS) {
            findInk(rule.activity.window.decorView)?.let { it.isAttachedToWindow && it.width > 0 && it.height > 0 } ==
                true
        }
        rule.waitForIdle()
        return findInk(rule.activity.window.decorView)!!
    }

    private fun event(action: Int, x: Float, y: Float, toolType: Int, downTime: Long): MotionEvent {
        val props = MotionEvent.PointerProperties().apply {
            id = 0
            this.toolType = toolType
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = 1f
        }
        return MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, 1,
            arrayOf(
                props,
            ),
            arrayOf(coords), 0, 0, 1f, 1f, 0, 0, 0, 0,
        )
    }

    /** A horizontal swipe from (x0, y) to (x1, y) with the given tool; returns whether the DOWN was consumed. */
    private fun swipe(view: InkPageView, x0: Float, x1: Float, y: Float, toolType: Int): Boolean {
        var consumed = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val downTime = SystemClock.uptimeMillis()
            consumed = view.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, x0, y, toolType, downTime))
            (1..STEPS).forEach { i ->
                view.dispatchTouchEvent(
                    event(MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / STEPS, y, toolType, downTime),
                )
            }
            view.dispatchTouchEvent(event(MotionEvent.ACTION_UP, x1, y, toolType, downTime))
        }
        return consumed
    }

    private fun waitForStrokes(view: InkPageView, count: Int) {
        rule.waitUntil(WAIT_MS) { view.strokes.size == count }
        assertEquals(count, view.strokes.size)
        // Let the ink library finish handing the stroke over before the next one starts.
        Thread.sleep(HANDOFF_PAUSE_MS)
        rule.waitForIdle()
    }

    @Test
    fun stylusDrawsAStroke() {
        val view = ink()
        assertTrue(swipe(view, 100f, 500f, 300f, MotionEvent.TOOL_TYPE_STYLUS))
        waitForStrokes(view, 1)
    }

    @Test
    fun stylusStillDrawsAfterTheActivityIsRecreated() {
        rule.activityRule.scenario.recreate()
        val view = ink()
        swipe(view, 100f, 500f, 300f, MotionEvent.TOOL_TYPE_STYLUS)
        waitForStrokes(view, 1)
    }

    @Test
    fun fingerIsIgnored() {
        val view = ink()
        assertFalse(swipe(view, 100f, 500f, 300f, MotionEvent.TOOL_TYPE_FINGER))
        rule.waitForIdle()
        assertEquals(0, view.strokes.size)
    }

    @Test
    fun undoRemovesTheStrokeJustDrawn() {
        val view = ink()
        swipe(view, 100f, 500f, 300f, MotionEvent.TOOL_TYPE_STYLUS)
        waitForStrokes(view, 1)
        rule.onNodeWithText("Desfazer").performClick()
        waitForStrokes(view, 0)
    }

    @Test
    fun eraserRemovesTheStrokeAndUndoBringsItBack() {
        val view = ink()
        swipe(view, 100f, 500f, 300f, MotionEvent.TOOL_TYPE_STYLUS)
        waitForStrokes(view, 1)
        rule.onNodeWithText("Borracha").performClick()
        rule.waitForIdle()
        swipe(view, 300f, 300f, 300f, MotionEvent.TOOL_TYPE_STYLUS)
        waitForStrokes(view, 0)
        rule.onNodeWithText("Desfazer").performClick()
        waitForStrokes(view, 1)
    }

    private companion object {
        const val STEPS = 10
        const val WAIT_MS = 10_000L
        const val HANDOFF_PAUSE_MS = 500L
    }
}
