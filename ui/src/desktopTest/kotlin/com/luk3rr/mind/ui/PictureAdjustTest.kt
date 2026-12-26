/*
 * Filename: PictureAdjustTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.IntRect
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.ui.app.Adjust
import com.luk3rr.mind.ui.app.Edge
import com.luk3rr.mind.ui.app.LocalImagePicker
import com.luk3rr.mind.ui.app.LocalPictures
import com.luk3rr.mind.ui.app.PictureEditor
import com.luk3rr.mind.ui.app.PictureLoader
import com.luk3rr.mind.ui.app.adjusted
import com.luk3rr.mind.ui.app.decodePicture
import com.luk3rr.mind.ui.app.encodePng
import com.luk3rr.mind.ui.app.keptBox
import com.luk3rr.mind.ui.app.picturesOf
import com.luk3rr.mind.ui.app.withPictures
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The cases of `transform.test.ts`, and the pixels the turns and cuts give. */
class PictureTransformTest {
    private val none = Adjust()

    @Test
    fun turningGoesAroundAndDropsTheCuts() {
        var adjust = none
        repeat(4) { adjust = adjust.turned(clockwise = true) }
        assertEquals(none, adjust)
        assertEquals(270, none.turned(clockwise = false).rotation)
        assertEquals(Adjust(rotation = 90), none.cut(Edge.LEFT, 30).turned(clockwise = true))
    }

    @Test
    fun cutsKeepATenthOfThePictureAndAreMeasuredAfterTheTurn() {
        assertEquals(IntRect(20, 0, 200, 75), keptBox(200, 100, none.cut(Edge.LEFT, 10).cut(Edge.BOTTOM, 25)))
        assertEquals(10, none.cut(Edge.LEFT, 80).cut(Edge.RIGHT, 80).right)
        assertEquals(0, none.cut(Edge.TOP, -5).top)
        assertEquals(90, none.cut(Edge.TOP, 400).top)
        assertEquals(IntRect(9, 0, 10, 10), keptBox(10, 10, Adjust(left = 90, right = 10)))
        assertEquals(IntRect(0, 20, 20, 40), keptBox(40, 20, Adjust(rotation = 90).cut(Edge.TOP, 50)))
    }

    /** A 4 by 2 picture, red on the left half and blue on the right one. */
    private fun halves(): ImageBitmap {
        val picture = ImageBitmap(4, 2)
        val canvas = Canvas(picture)
        fun fill(x: Float, color: Color) = canvas.drawRect(
            androidx.compose.ui.geometry.Rect(Offset(x, 0f), Size(2f, 2f)),
            Paint().apply {
                this.color = color
            },
        )
        fill(0f, Color.Red)
        fill(2f, Color.Blue)
        return picture
    }

    private fun corners(picture: ImageBitmap): List<Color> {
        val pixels = picture.toPixelMap()
        return listOf(pixels[0, 0], pixels[picture.width - 1, picture.height - 1])
    }

    @Test
    fun thePixelsFollowTheTurnAndTheCut() {
        assertEquals(listOf(Color.Red, Color.Blue), corners(adjusted(halves(), Adjust())))
        val right = adjusted(halves(), Adjust(rotation = 90))
        assertEquals(2 to 4, right.width to right.height)
        assertEquals(listOf(Color.Red, Color.Blue), corners(right))
        assertEquals(listOf(Color.Blue, Color.Red), corners(adjusted(halves(), Adjust(rotation = 180))))
        assertEquals(listOf(Color.Blue, Color.Red), corners(adjusted(halves(), Adjust(rotation = 270))))
        val kept = adjusted(halves(), Adjust(left = 50))
        assertEquals(2, kept.width)
        assertEquals(listOf(Color.Blue, Color.Blue), corners(kept))
        assertEquals(2, checkNotNull(decodePicture(encodePng(kept))).width)
    }
}

@OptIn(ExperimentalTestApi::class)
class PictureRowsTest {
    private val api = ScriptedImages()
    private var images = JsonObject(emptyMap())

    private fun ComposeUiTest.editor(vararg refs: ImageRef, bytes: ByteArray? = byteArrayOf(1, 2, 3)) {
        images = withPictures(JsonObject(emptyMap()), "front", refs.toList())
        val loader = PictureLoader(ScriptedCore(ScriptedStudy(cards(1)), images = api), 1)
        setContent {
            AttachBack()
            var current by mutableStateOf(images)
            CompositionLocalProvider(LocalPictures provides loader, LocalImagePicker provides { bytes }) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PictureEditor(current, "front", "frente") {
                        current = it
                        images = it
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun refs() = picturesOf(images, "front")

    private fun ComposeUiTest.click(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    /** The buttons of the dialog, which do not scroll with it. */
    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    @Test
    fun picturesAreDescribedAndMoved() = runComposeUiTest {
        editor(ImageRef(THERE, alt = "um"), ImageRef(GONE))
        onNodeWithTag("picture-up-front-0").assertIsNotEnabled()
        onNodeWithTag("picture-alt-front-1").performScrollTo().performTextReplacement("dois")
        waitForIdle()
        click("picture-down-front-0")
        assertEquals(listOf(ImageRef(GONE, alt = "dois"), ImageRef(THERE, alt = "um")), refs())
        click("picture-up-front-1")
        onNodeWithTag("picture-alt-front-0").performScrollTo().performTextReplacement("")
        waitForIdle()
        assertEquals(listOf(ImageRef(THERE), ImageRef(GONE, alt = "dois")), refs())
    }

    @Test
    fun replacingKeepsThePlaceAndTheDescription() = runComposeUiTest {
        editor(ImageRef(GONE, source = THERE, alt = "figura"), ImageRef(GONE))
        click("picture-replace-front-0")
        assertEquals(listOf(ImageRef(THERE, alt = "figura"), ImageRef(GONE)), refs())
    }

    @Test
    fun aTurnedPictureIsStoredAsANewOneThatRemembersTheOriginal() = runComposeUiTest {
        editor(ImageRef(THERE, alt = "figura"))
        click("picture-edit-front-0")
        onNodeWithTag("adjust-use").assertIsEnabled()
        onNodeWithTag("adjust-right").performScrollTo()
        press("adjust-right")
        onNodeWithTag("adjust-cut-LEFT").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(25f) }
        waitForIdle()
        onNodeWithTag("adjust-label-LEFT").assertTextContains("(25%)", substring = true)
        press("adjust-use")
        assertEquals(listOf(ImageRef(THERE, source = THERE, alt = "figura")), refs())
        assertTrue(api.put.single().confirmLarge)
    }

    @Test
    fun withoutAChangeTheOriginalComesBack() = runComposeUiTest {
        editor(ImageRef(GONE, source = THERE))
        click("picture-edit-front-0")
        onNodeWithTag("adjust-left").performScrollTo()
        press("adjust-left")
        onNodeWithTag("adjust-reset").performScrollTo()
        press("adjust-reset")
        press("adjust-use")
        assertEquals(listOf(ImageRef(THERE)), refs())
        assertTrue(api.put.isEmpty())
    }

    @Test
    fun aPictureThatCannotBeReadIsNotAdjusted() = runComposeUiTest {
        editor(ImageRef(GONE))
        click("picture-edit-front-0")
        onNodeWithTag("adjust-problem").assertTextContains("Imagem indisponível", substring = true)
        onNodeWithTag("adjust-use").assertIsNotEnabled()
        press("adjust-cancel")
        onNodeWithTag("adjust-problem").assertDoesNotExist()
    }

    @Test
    fun escClosesTheAdjustOfAPicture() = runComposeUiTest {
        editor(ImageRef(GONE))
        click("picture-edit-front-0")
        escCloses("adjust-cancel")
    }
}
