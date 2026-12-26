/*
 * Filename: BookCopiesScreenTest.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FileState
import com.luk3rr.mind.ui.app.BookPicker
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.PickedBook
import com.luk3rr.mind.ui.app.wishedText
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MEGABYTE = 1024L * 1024L

/** A book whose file is only on the computer. */
internal fun remoteBook(uid: String, title: String) = book(uid, title, BookStatus.REMOTE)
    .copy(here = false, elsewhere = listOf("PC"), size = 285 * MEGABYTE)

/** The copies of books on the screen: fetching, removing and adding, on a tablet and on a computer. */
@OptIn(ExperimentalTestApi::class)
class BookCopiesScreenTest {
    private fun tablet(vararg books: BookView) = ScriptedAcervo(books.toMutableList(), folders = setOf("/app/books"))
        .apply { fixed = "/app/books" }

    private fun ComposeUiTest.start(acervo: ScriptedAcervo, pick: BookPicker? = null) {
        setContent {
            AttachBack()
            Box(Modifier.width(1000.dp).fillMaxHeight()) {
                MindApp(
                    { ScriptedCore(ScriptedStudy(cards(1)), acervo = acervo) },
                    "/data",
                    { NOW },
                    { 0 },
                    memory = Prefs(),
                    pickBook = pick,
                )
            }
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onNodeWithTag("open-acervo").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.waitFor(tag: String) = waitUntil(timeoutMillis = 5_000) {
        onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun ComposeUiTest.line(uid: String) = onNodeWithTag("book-copy-$uid", useUnmergedTree = true)

    @Test
    fun aBookOfTheComputerIsAskedForAfterAConfirmationAndTheRequestCanBeCancelled() = runComposeUiTest {
        val acervo = tablet(remoteBook("r", "Princípios de Química"))
        start(acervo)
        waitFor("book-r")
        line("r").assertTextEquals("Em PC")
        onNodeWithTag("book-fetch-r", useUnmergedTree = true).performClick()
        onNodeWithText("“Princípios de Química” (285,0 MB) está em PC.").assertExists()
        onNodeWithTag("book-confirm").performClick()
        waitFor("book-cancel-r")
        line("r").assertTextEquals("Esperando PC")
        onNodeWithTag("book-cancel-r", useUnmergedTree = true).performClick()
        waitFor("book-fetch-r")
        assertEquals(listOf("ask:r", "cancel:r"), acervo.calls)
    }

    @Test
    fun escClosesTheDialogsThatFetchAndRemoveACopy() = runComposeUiTest {
        start(tablet(remoteBook("r", "Princípios de Química"), book("a", "Cálculo").copy(managed = true)))
        waitFor("book-r")
        onNodeWithTag("book-fetch-r", useUnmergedTree = true).performClick()
        escCloses("book-confirm")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-drop-a").performClick()
        escCloses("book-confirm")
    }

    @Test
    fun theOnlyCopyIsRemovedOnlyAfterAWarningThatSaysSo() = runComposeUiTest {
        val acervo = tablet(book("a", "Apostila").copy(managed = true))
        start(acervo)
        waitFor("book-a")
        line("a").assertTextEquals("✓ Neste aparelho")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-drop-a").performClick()
        onNodeWithText("Única cópia").assertExists()
        onNodeWithTag("book-confirm").assertTextContains("Apagar a única cópia").performClick()
        waitForIdle()
        line("a").assertTextEquals("Nenhum aparelho tem o arquivo")
        assertEquals(listOf("drop:a"), acervo.calls)
    }

    @Test
    fun aPdfOfTheTabletIsAddedThroughTheChooser() = runComposeUiTest {
        val acervo = tablet()
        start(acervo, pick = { PickedBook("apostila.pdf") { } })
        waitFor("acervo-empty")
        onNodeWithTag("acervo-add").performClick()
        waitFor("book-new")
        onNodeWithTag("acervo-notice").assertTextEquals("“apostila.pdf” entrou no Acervo.")
        assertEquals(listOf("add:apostila.pdf"), acervo.calls)
        onAllNodesWithTag("acervo-rescan").assertCountEquals(0)
    }

    @Test
    fun theComputerWithoutAFolderListsTheBooksAndAsksForTheFolderBeforeFetching() = runComposeUiTest {
        val acervo = ScriptedAcervo(mutableListOf(remoteBook("r", "Redes")))
        start(acervo)
        waitFor("book-r")
        onNodeWithTag("book-fetch-r", useUnmergedTree = true).performClick()
        onNodeWithText("Escolha a pasta do Acervo").assertExists()
        onAllNodesWithTag("book-confirm").assertCountEquals(0)
        assertEquals(emptyList(), acervo.calls)
    }

    @Test
    fun theCardSaysWhereARequestedBookIs() {
        val book = remoteBook("r", "Redes").copy(wished = true)
        fun at(stage: FileStage, done: Long = 0) =
            wishedText(book, FileState("book/r", "acervo", "Redes", 285 * MEGABYTE, stage, done, "PC"))
        assertEquals("Baixando de PC · 62% de 285,0 MB", at(FileStage.FETCHING, 285 * MEGABYTE * 62 / 100 + 1))
        assertEquals("Na fila · 285,0 MB", at(FileStage.QUEUED))
        assertEquals("Sem espaço (285,0 MB)", at(FileStage.NO_SPACE))
        assertEquals("Falhou: o arquivo não confere", at(FileStage.FAILED))
        assertEquals("Esperando PC", at(FileStage.WAITING))
        assertEquals("Esperando um aparelho", wishedText(book.copy(elsewhere = emptyList()), null))
    }
}
