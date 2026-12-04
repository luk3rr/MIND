/*
 * Filename: InkPageView.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.geometry.ImmutableVec
import androidx.ink.geometry.MutableBox
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import androidx.input.motionprediction.MotionEventPredictor

/** What the pen does on the page. The stylus eraser end always erases, whatever the tool. */
enum class InkTool { PEN, ERASER }

private const val PEN_SIZE_PX = 4f
private const val PEN_EPSILON = 0.1f
private const val ERASER_RADIUS_PX = 14f

private fun isEmulator() = Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish"

/** Draws the strokes that are already done; the stroke being drawn lives in [InProgressStrokesView]. */
private class FinishedStrokesLayer(context: Context) : View(context) {
    private val renderer = CanvasStrokeRenderer.create()
    private val identity = Matrix()
    var strokes: List<Stroke> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        strokes.forEach { renderer.draw(canvas, it, identity) }
    }
}

/**
 * One PDF page with ink over it. Only the stylus draws or erases: a touch that starts with a finger or a
 * palm is not consumed, so the page can still be scrolled by hand. The strokes are kept by the owner of
 * the view; this view only reports the ones that were drawn or erased.
 */
class InkPageView(context: Context) : FrameLayout(context) {
    private val pageImage = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
    private val finishedLayer = FinishedStrokesLayer(context)
    private val live = InProgressStrokesView(context)
    private val predictor = MotionEventPredictor.newInstance(this)
    private val brush = Brush.createWithColorIntArgb(StockBrushes.pressurePen(), Color.BLUE, PEN_SIZE_PX, PEN_EPSILON)
    private val eraseBox = MutableBox()

    var tool: InkTool = InkTool.PEN
    var onStrokeDrawn: (Stroke) -> Unit = {}
    var onStrokesErased: (List<Stroke>) -> Unit = {}

    /** The strokes of the page; the ones touched by an erase in progress are hidden until it ends. */
    var strokes: List<Stroke> = emptyList()
        set(value) {
            field = value
            refreshLayer()
        }

    private var drawingId: InProgressStrokeId? = null
    private var activePointer = NO_POINTER
    private var erasing = false
    private val erased = mutableListOf<Stroke>()

    init {
        addView(pageImage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(finishedLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(live, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // The low-latency (front buffer) path is unstable on the emulator's software GPU: it throws or hangs
        // when two strokes follow each other. Real devices keep it; only the emulator uses the other helper.
        @Suppress("DEPRECATION") // No other way to choose the helper.
        live.useHighLatencyRenderHelper = isEmulator()
        // Without this, a second view in the same process (a recreated activity) never hands its strokes over.
        live.eagerInit()
        live.addFinishedStrokesListener(
            object : InProgressStrokesFinishedListener {
                override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
                    strokes.values.forEach(onStrokeDrawn)
                    live.removeFinishedStrokes(strokes.keys)
                }
            },
        )
    }

    fun setPage(bitmap: Bitmap) = pageImage.setImageBitmap(bitmap)

    private fun refreshLayer() {
        finishedLayer.strokes = if (erased.isEmpty()) strokes else strokes.filter { it !in erased }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            return isStylus(event.getToolType(0)) && begin(event)
        }
        val pointerIndex = event.findPointerIndex(activePointer)
        if (activePointer == NO_POINTER || pointerIndex < 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> move(event, pointerIndex)

            MotionEvent.ACTION_UP -> finish(event, cancelled = false)

            MotionEvent.ACTION_CANCEL -> finish(event, cancelled = true)

            MotionEvent.ACTION_POINTER_UP ->
                if (event.actionIndex == pointerIndex) finish(event, cancelled = false)
        }
        return true
    }

    private fun isStylus(toolType: Int) =
        toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER

    private fun begin(event: MotionEvent): Boolean {
        activePointer = event.getPointerId(0)
        erasing = tool == InkTool.ERASER || event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        parent?.requestDisallowInterceptTouchEvent(true)
        requestUnbufferedDispatch(event)
        predictor.record(event)
        if (erasing) {
            eraseAt(event.x, event.y)
        } else {
            drawingId = live.startStroke(event, activePointer, brush)
        }
        return true
    }

    private fun move(event: MotionEvent, pointerIndex: Int) {
        predictor.record(event)
        if (erasing) {
            for (i in 0 until event.historySize) {
                eraseAt(event.getHistoricalX(pointerIndex, i), event.getHistoricalY(pointerIndex, i))
            }
            eraseAt(event.getX(pointerIndex), event.getY(pointerIndex))
        } else {
            drawingId?.let { live.addToStroke(event, activePointer, it, predictor.predict()) }
        }
    }

    private fun finish(event: MotionEvent, cancelled: Boolean) {
        drawingId?.let { id ->
            if (cancelled) live.cancelStroke(id, event) else live.finishStroke(event, activePointer, id)
        }
        val hit = erased.toList()
        erased.clear()
        if (hit.isNotEmpty()) {
            if (cancelled) refreshLayer() else onStrokesErased(hit)
        }
        drawingId = null
        activePointer = NO_POINTER
        erasing = false
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    /** Marks the strokes under the point as erased; they disappear now and leave the page when the touch ends. */
    private fun eraseAt(x: Float, y: Float) {
        eraseBox.populateFromCenterAndDimensions(ImmutableVec(x, y), 2 * ERASER_RADIUS_PX, 2 * ERASER_RADIUS_PX)
        val hit = strokes.filter { it !in erased && it.shape.computeCoverageIsGreaterThan(eraseBox, 0f) }
        if (hit.isEmpty()) return
        erased += hit
        refreshLayer()
    }

    private companion object {
        const val NO_POINTER = -1
    }
}
