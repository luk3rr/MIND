/*
 * Filename: AttachPicturesTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.ui.app.LocalImagePicker
import com.luk3rr.mind.ui.app.LocalPictures
import com.luk3rr.mind.ui.app.PictureEditor
import com.luk3rr.mind.ui.app.PictureLoader
import com.luk3rr.mind.ui.app.Section
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AttachPicturesTest {
    private fun androidx.compose.ui.test.ComposeUiTest.editor(
        api: ScriptedImages,
        bytes: ByteArray?,
        start: JsonObject = JsonObject(emptyMap()),
    ): () -> JsonObject {
        var images = start
        val loader = PictureLoader(ScriptedCore(ScriptedStudy(cards(1)), images = api), 1)
        setContent {
            var current by mutableStateOf(images)
            CompositionLocalProvider(LocalPictures provides loader, LocalImagePicker provides { bytes }) {
                PictureEditor(current, "front", "frente") {
                    current = it
                    images = it
                }
            }
        }
        return { images }
    }

    @Test
    fun aChosenPictureIsStoredAndAddedToTheField() = runComposeUiTest {
        val api = ScriptedImages()
        val result = editor(api, byteArrayOf(1, 2, 3))
        onNodeWithTag("picture-add-front").performClick()
        waitForIdle()
        assertEquals(1, api.put.size)
        val refs = result().getValue("front").jsonArray
        assertEquals(THERE, refs.single().jsonObject.getValue("hash").jsonPrimitive.content)
        onNodeWithTag("picture-front-0").assertIsDisplayed()
    }

    @Test
    fun givingUpTheChooserChangesNothing() = runComposeUiTest {
        val api = ScriptedImages()
        val result = editor(api, null)
        onNodeWithTag("picture-add-front").performClick()
        waitForIdle()
        assertTrue(api.put.isEmpty())
        assertTrue(result().isEmpty())
    }

    @Test
    fun aRefusedFileSaysWhy() = runComposeUiTest {
        val api = ScriptedImages()
        editor(api, ByteArray(0))
        onNodeWithTag("picture-add-front").performClick()
        waitForIdle()
        onNodeWithTag("picture-error-front").assertTextContains("Este formato de imagem não é aceito.")
    }

    @Test
    fun aLargeFileWaitsForTheYesOfThePerson() = runComposeUiTest {
        val api = ScriptedImages()
        val result = editor(api, ByteArray(2000) { 1 })
        onNodeWithTag("picture-add-front").performClick()
        waitForIdle()
        onNodeWithText("O arquivo é grande (20 MB ou mais). Anexar mesmo assim?").assertIsDisplayed()
        assertTrue(result().isEmpty())
        onNodeWithTag("picture-large-yes-front").performClick()
        waitForIdle()
        assertEquals(true, api.put.last().confirmLarge)
        assertEquals(1, result().getValue("front").jsonArray.size)
    }

    @Test
    fun aPictureCanBeTakenOutAndTheFieldGoesWithIt() = runComposeUiTest {
        val api = ScriptedImages()
        val start = kotlinx.serialization.json.Json.parseToJsonElement("{\"front\":[{\"hash\":\"$THERE\"}]}").jsonObject
        val result = editor(api, null, start)
        onNodeWithTag("picture-remove-front-0").performClick()
        waitForIdle()
        assertTrue(result().isEmpty())
    }

    @Test
    fun openingAWorkspaceRemovesTheUnusedPicturesWithoutSayingSo() = runComposeUiTest {
        val api = ScriptedImages()
        show(ScriptedCore(ScriptedStudy(cards(1)), library = library(), images = api))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        onNodeWithTag("images-card").assertDoesNotExist()
        assertEquals(1, api.sweeps)
        // The recent ones are kept: they may belong to an item still being written.
        assertEquals(listOf<Boolean?>(null), api.sweepsNow)
    }

    @Test
    fun aDeviceThatOnlyReadsRemovesNoPicture() = runComposeUiTest {
        val api = ScriptedImages()
        show(ScriptedCore(ScriptedStudy(cards(1)), readOnly = true, library = library(), images = api))
        goTo(Section.BIBLIOTECA)
        waitForIdle()
        assertEquals(0, api.sweeps)
    }
}
