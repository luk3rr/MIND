/*
 * Filename: PicturesTest.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.ImageApi
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImageData
import com.luk3rr.mind.core.contract.ImageGetInput
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImagePutOutput
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.ImageStats
import com.luk3rr.mind.core.contract.ImageSweepInput
import com.luk3rr.mind.core.contract.ImageSweepOutput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StoredImageInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.ui.app.LocalPictures
import com.luk3rr.mind.ui.app.PictureLoader
import com.luk3rr.mind.ui.app.Pictures
import com.luk3rr.mind.ui.app.STUDY_SCREEN_TAG
import com.luk3rr.mind.ui.app.picturesOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

internal const val THERE = "1111111111111111111111111111111111111111111111111111111111111111"
internal const val GONE = "2222222222222222222222222222222222222222222222222222222222222222"

/** A real 160 by 90 PNG, drawn and encoded by Skia. */
internal fun png(): ByteArray {
    val surface = Surface.makeRasterN32Premul(160, 90)
    surface.canvas.clear(0xFFCC4444.toInt())
    surface.canvas.drawRect(Rect.makeXYWH(40f, 20f, 80f, 50f), Paint().apply { color = 0xFF4466CC.toInt() })
    return checkNotNull(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)).bytes
}

internal class ScriptedImages(var stats: ImageStats = ImageStats(3, 3_000_000L, 1, 1_000_000L)) : ImageApi {
    val asked = mutableListOf<String>()
    val put = mutableListOf<ImagePutInput>()
    var sweeps = 0
    val sweepsNow = mutableListOf<Boolean?>()

    override suspend fun put(input: ImagePutInput): Result<ImagePutOutput> {
        put += input
        val info = StoredImageInfo("image/png", input.bytes.size, 160, 90, false)
        return when {
            input.bytes.isEmpty() -> fail(ErrorCode.IMAGE_UNSUPPORTED, "Este formato de imagem não é aceito.")
            input.bytes.size > 1000 && !input.confirmLarge -> Result.Ok(ImagePutOutput(false, null, info, "LARGE_FILE"))
            else -> Result.Ok(ImagePutOutput(true, ImageRef(THERE), info, null))
        }
    }

    override suspend fun stats(input: WorkspaceOnlyInput): Result<ImageStats> = Result.Ok(stats)

    override suspend fun sweep(input: ImageSweepInput): Result<ImageSweepOutput> {
        sweeps += 1
        sweepsNow += input.now
        val freed = stats.unusedBytes
        val removed = stats.unusedCount
        stats = ImageStats(stats.count - removed, stats.bytes - freed, 0, 0L)
        return Result.Ok(ImageSweepOutput(removed, freed))
    }

    override suspend fun get(input: ImageGetInput): Result<ImageData> {
        asked += input.hash
        return if (input.hash == THERE) {
            Result.Ok(ImageData("data:image/png;base64," + Base64.encode(png()), "image/png", 100, 8, 8))
        } else {
            fail(ErrorCode.IMAGE_NOT_FOUND, "A imagem não foi encontrada.")
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class PicturesTest {
    private val images = Json.parseToJsonElement(
        "{\"front\":[{\"hash\":\"$THERE\",\"alt\":\"Xadrez\"}],\"back\":[{\"hash\":\"$GONE\",\"alt\":\"Perdida\"}]}",
    ).jsonObject

    @Test
    fun theRefsOfAFieldAreReadInOrderAndAMissingFieldHasNone() {
        assertEquals(listOf(THERE), picturesOf(images, "front").map { it.hash })
        assertEquals("Xadrez", picturesOf(images, "front").single().alt)
        assertEquals(emptyList(), picturesOf(images, "statement"))
        assertEquals(emptyList(), picturesOf(null, "front"))
    }

    @Test
    fun aStoredPictureIsShownAndAMissingOneSaysSo() = runComposeUiTest {
        val api = ScriptedImages()
        val loader = PictureLoader(ScriptedCore(ScriptedStudy(cards(1)), images = api), 1)
        setContent {
            CompositionLocalProvider(LocalPictures provides loader) {
                Pictures(images, "front")
                Pictures(images, "back")
            }
        }
        waitForIdle()
        onNodeWithTag("picture-front-0").assertIsDisplayed()
        onNodeWithText("[imagem não encontrada: Perdida]").assertIsDisplayed()
    }

    @Test
    fun theSamePictureIsAskedForOnlyOnce() = runComposeUiTest {
        val api = ScriptedImages()
        val loader = PictureLoader(ScriptedCore(ScriptedStudy(cards(1)), images = api), 1)
        setContent {
            CompositionLocalProvider(LocalPictures provides loader) {
                Pictures(images, "front")
                Pictures(images, "front")
            }
        }
        waitForIdle()
        assertEquals(1, api.asked.count { it == THERE })
    }

    @Test
    fun aClickShowsThePictureLargeAndTheKeyboardStillStudiesAfterIt() = runComposeUiTest {
        val card = cardOf(7, images = images)
        show(ScriptedCore(ScriptedStudy(listOf(card)), images = ScriptedImages()))
        onNodeWithTag("study-now").performClick()
        waitForIdle()

        onNodeWithTag("picture-front-0").performClick()
        waitForIdle()
        onNodeWithTag("picture-zoom").assertIsDisplayed()
        onNodeWithTag("picture-zoom-close").performClick()
        waitForIdle()

        onNodeWithTag("picture-zoom").assertDoesNotExist()
        onNodeWithTag(STUDY_SCREEN_TAG).performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        onNodeWithText("Resposta 7").assertIsDisplayed()
    }

    @Test
    fun escClosesThePictureShownLarge() = runComposeUiTest {
        show(ScriptedCore(ScriptedStudy(listOf(cardOf(7, images = images))), images = ScriptedImages()))
        onNodeWithTag("study-now").performClick()
        waitForIdle()
        onNodeWithTag("picture-front-0").performClick()
        escCloses("picture-zoom")
    }
}
