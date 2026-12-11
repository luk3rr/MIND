/*
 * Filename: PdfReaderTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileInputStream

private const val WAIT_MS = 20_000L
private const val PAGES = 40
private const val LINE = "caminhos curtos ligam todos os pontos"

/**
 * A PDF material is opened from the library on the real app and read with fingers and the pen. The pictures of the
 * screen are left in `/sdcard/Download` to be looked at.
 */
class PdfReaderTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        FileInputStream(output.fileDescriptor).use { it.readBytes() }
        output.close()
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        SystemClock.sleep(500)
        shell("screencap -p /sdcard/Download/mind-reader-$name.png")
    }

    private fun waitFor(tag: String) = rule.waitUntil(WAIT_MS) {
        rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun gone(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()

    private fun text(tag: String) =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun pressBack() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun write(file: File) {
        val document = PdfDocument()
        val paint = Paint().apply { textSize = 16f }
        repeat(PAGES) { at ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, at + 1).create())
            repeat(20) { line -> page.canvas.drawText("Pagina ${at + 1}: $LINE", 60f, 80f + line * 34f, paint) }
            document.finishPage(page)
        }
        file.parentFile?.mkdirs()
        file.outputStream().use(document::writeTo)
        document.close()
    }

    /** A new workspace with three PDF materials: the second one has an original that never arrived. */
    private fun libraryWithMaterials() {
        rule.onNodeWithText("Abrir").performClick()
        waitFor("folder-start")
        rule.onNodeWithTag("folder-start").performClick()
        waitFor("workspace-new")
        rule.onNodeWithTag("workspace-new").performClick()
        waitFor("workspace-name")
        rule.onNodeWithTag("workspace-name").performTextInput("Grafos")
        rule.onNodeWithText("Criar").performClick()
        waitFor("open-1")
        rule.onNodeWithTag("open-1").performClick()
        waitFor("bar-theme")
        val data = File(instrumentation.targetContext.filesDir, "mind")
        val workspace = File(data, "workspaces").listFiles()!!.single { File(it, "workspace.db").isFile }
        write(File(workspace, "files/a/grafos.pdf"))
        write(File(workspace, "files/c/arvores.pdf"))
        // The same SQLite the app has the file open with: two copies of the library in one process corrupt it.
        val database = BundledSQLiteDriver().open(File(workspace, "workspace.db").path)
        try {
            listOf(
                "Grafos" to "files/a/grafos.pdf",
                "Redes" to "files/b/redes.pdf",
                "Arvores" to "files/c/arvores.pdf",
            ).forEach { (title, path) ->
                database.execSQL(
                    "INSERT INTO material (title, kind, filename, stored_path, status, page_count, created_at) " +
                        "VALUES ('$title', 'pdf', '${path.substringAfterLast('/')}', '$path', 'ready', $PAGES, " +
                        "'2026-12-09T12:00:00Z')",
                )
            }
        } finally {
            database.close()
        }
        rule.onNodeWithTag("menu-BIBLIOTECA").performClick()
        waitFor("read-1")
    }

    /** A drag of the stylus over the screen, as the system would deliver it. */
    private fun pen(from: Offset, to: Offset) {
        val down = SystemClock.uptimeMillis()
        val steps = 8
        (0..steps + 1).forEach { step ->
            val action = when (step) {
                0 -> MotionEvent.ACTION_DOWN
                steps + 1 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val at = from + (to - from) * (minOf(step, steps) / steps.toFloat())
            val properties = MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_STYLUS
            }
            val coords = MotionEvent.PointerCoords().apply {
                x = at.x
                y = at.y
                pressure = 1f
            }
            val event = MotionEvent.obtain(
                down, down + step * 16L, action, 1, arrayOf(properties), arrayOf(coords),
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0,
            )
            instrumentation.sendPointerSync(event)
            event.recycle()
        }
        instrumentation.waitForIdleSync()
    }

    /** The place on the screen of a point of a page on screen, given in points of it. */
    private fun onPage(number: Int, x: Float, y: Float): Offset {
        val node = rule.onNodeWithTag("reader-page-$number").fetchSemanticsNode()
        val scale = node.size.width / 595f
        return node.positionOnScreen + Offset(x * scale, y * scale)
    }

    private fun inPage(number: Int, x: Float, y: Float): Offset {
        val node = rule.onNodeWithTag("reader-page-$number").fetchSemanticsNode()
        val scale = node.size.width / 595f
        return Offset(x * scale, y * scale)
    }

    @Test
    fun aMaterialIsReadWithFingersAndThePen() {
        libraryWithMaterials()
        picture("library")

        val asked = SystemClock.uptimeMillis()
        rule.onNodeWithTag("read-1").performClick()
        waitFor("reader-image-1")
        println("PdfReaderTest: first page after ${SystemClock.uptimeMillis() - asked} ms")
        picture("open")

        // A held finger selects a word; the system back button lets it go before anything else.
        rule.onNodeWithTag("reader-page-1").performTouchInput { longClick(inPage(1, 80f, 75f)) }
        waitFor("selection-panel")
        picture("selection")
        pressBack()
        assertTrue(gone("selection-panel"))

        pen(onPage(1, 62f, 74f), onPage(1, 300f, 142f))
        waitFor("selection-panel")
        assertTrue(text("selection-info"), text("selection-info").substringBefore(' ').toInt() > 20)
        picture("pen")
        pressBack()

        // Two fingers enlarge the page and two taps fit it again.
        val fitted = text("reader-zoom")
        rule.onNodeWithTag("reader-area").performTouchInput {
            pinch(
                center - Offset(60f, 0f),
                center - Offset(160f, 0f),
                center + Offset(60f, 0f),
                center + Offset(160f, 0f),
            )
        }
        rule.waitForIdle()
        assertTrue(text("reader-zoom") != fitted)
        picture("zoomed")
        rule.onNodeWithTag("reader-area").performTouchInput {
            click(center)
            advanceEventTime(80)
            click(center)
        }
        rule.waitUntil(WAIT_MS) { text("reader-zoom") == fitted }

        // A finger scrolls the pages that come one after the other, and by page a swipe turns them.
        rule.onNodeWithTag("reader-area").performTouchInput {
            swipe(Offset(centerX, bottom - 10f), Offset(centerX, top + 10f))
        }
        rule.waitForIdle()
        rule.onNodeWithTag("reader-mode").performClick()
        rule.onNodeWithTag("reader-mode-0").performClick()
        rule.waitForIdle()
        val before = text("reader-position")
        rule.onNodeWithTag("reader-area").performTouchInput {
            swipe(Offset(right - 40f, centerY), Offset(left + 40f, centerY))
        }
        rule.waitUntil(WAIT_MS) { text("reader-position") != before }
        // The page turned to is drawn, not only counted.
        waitFor("reader-image-${text("reader-position").split(' ')[1]}")
        picture("by-page")

        pressBack()
        waitFor("read-1")
        rule.onNodeWithTag("read-2").performClick()
        rule.waitForIdle()
        picture("missing")
    }

    /** Whether the status and the navigation bars of the system are on screen. */
    private fun systemBarsShown(): Boolean = rule.runOnUiThread {
        // One bar at a time: a mask that has the caption bar, which this window does not, is never visible.
        val insets = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)!!
        insets.isVisible(WindowInsetsCompat.Type.statusBars()) ||
            insets.isVisible(WindowInsetsCompat.Type.navigationBars())
    }

    private fun height(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height

    private fun tapPages() {
        // Longer than a double tap apart from the one before.
        SystemClock.sleep(600)
        rule.onNodeWithTag("reader-area").performTouchInput { click(center) }
        rule.waitForIdle()
    }

    @Test
    fun anotherPdfIsOpenedFromTheReaderAndFromTheReadingMode() {
        libraryWithMaterials()
        rule.onNodeWithTag("read-1").performClick()
        waitFor("reader-image-1")

        rule.onNodeWithTag("pdf-add").performClick()
        waitFor("picker-material-3")
        // The original that never arrived is not offered.
        assertTrue(gone("picker-material-2"))
        picture("picker")
        rule.onNodeWithTag("picker-query").performTextInput("ARVORE")
        rule.waitForIdle()
        assertTrue(gone("picker-material-1"))
        rule.onNodeWithTag("picker-material-3").performClick()
        waitFor("pdf-tab-1")
        waitFor("reader-image-1")
        picture("two-tabs")

        // In the reading mode, from the list of the floating bar.
        rule.onNodeWithTag("reading-enter").performClick()
        waitFor("reading-page")
        tapPages()
        waitFor("reading-bar")
        rule.onNodeWithTag("pdfs-open").performClick()
        waitFor("pdfs-add")
        picture("menu-add")
        rule.onNodeWithTag("pdfs-add").performClick()
        waitFor("picker-material-1")
        rule.onNodeWithTag("picker-material-1").performClick()
        rule.waitUntil(WAIT_MS) { gone("picker-query") }
        assertTrue("the reading mode goes on", !gone("reading-page"))
    }

    @Test
    fun theReadingModeLeavesOnlyThePagesAndTheFocusModeTakesTheBarsOfTheSystem() {
        libraryWithMaterials()
        rule.onNodeWithTag("read-1").performClick()
        waitFor("reader-image-1")
        val withControls = height("reader-area")

        rule.onNodeWithTag("reading-enter").performClick()
        waitFor("reading-page")
        assertTrue(gone("reader-panel") && gone("reader-back") && gone("menu-BIBLIOTECA"))
        assertTrue("the pages grew", height("reader-area") > withControls)
        assertTrue("the reading mode keeps the bars of the system", systemBarsShown())
        picture("reading")

        tapPages()
        waitFor("reading-bar")
        picture("reading-bar")
        rule.onNodeWithTag("reading-focus").performClick()
        rule.waitUntil(WAIT_MS) { !systemBarsShown() }
        picture("focus")

        // Selecting text still works, and back lets the selection go before it leaves the mode.
        rule.onNodeWithTag("reader-page-1").performTouchInput { longClick(inPage(1, 80f, 75f)) }
        waitFor("selection-panel")
        picture("focus-selection")
        pressBack()
        assertTrue(gone("selection-panel") && !gone("reading-page"))

        // Back leaves both modes at once, with the reader still open; the next one closes it.
        pressBack()
        rule.waitUntil(WAIT_MS) { systemBarsShown() }
        assertTrue(gone("reading-page") && !gone("reader-back"))
        pressBack()
        waitFor("read-1")
    }
}
