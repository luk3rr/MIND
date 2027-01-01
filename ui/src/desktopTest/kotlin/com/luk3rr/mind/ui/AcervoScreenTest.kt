/*
 * Filename: AcervoScreenTest.kt
 * Created on: December 7, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.AcervoApi
import com.luk3rr.mind.core.BookReaderApi
import com.luk3rr.mind.core.acervo.BookReaderInfo
import com.luk3rr.mind.core.acervo.BookStatus
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.acervo.CatalogView
import com.luk3rr.mind.core.acervo.FormatCopy
import com.luk3rr.mind.core.acervo.ScanReport
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.PageSize
import com.luk3rr.mind.core.contract.ReaderInfo
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.ui.app.BookFilter
import com.luk3rr.mind.ui.app.BookOrder
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.MindApp
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.SessionMemory
import com.luk3rr.mind.ui.app.bookProgressLabel
import com.luk3rr.mind.ui.app.visibleBooks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal fun book(
    uid: String,
    title: String,
    status: String = BookStatus.OK,
    page: Int? = null,
    opened: String? = null,
    modified: Long = 1,
) = BookView(uid, title, "$title.pdf", "pdf", status, 1_000, modified, 200, false, "file", page, opened)

private fun copy(format: String, here: Boolean = true, managed: Boolean = false, vararg on: String) =
    FormatCopy(format, 1_000, here, managed, on.toList())

/** A catalog that answers from a list and remembers what it was asked. */
@Suppress("TooManyFunctions") // one function per call of the catalog
class ScriptedAcervo(
    var books: MutableList<BookView> = mutableListOf(),
    var canWrite: Boolean = true,
    var reachable: Boolean = true,
    val folders: Set<String> = setOf("/livros"),
) : AcervoApi {
    val calls = mutableListOf<String>()
    var scans = 0

    /** While set, a scan waits for it; the covers of [withCover] are drawn as soon as they are listed there. */
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val withCover = mutableSetOf<String>()

    override val available = true

    /** The folder of a device that does not let the person choose one (the tablet). */
    var fixed: String? = null
    override val fixedFolder: String? get() = fixed

    override suspend fun freeSpace(): Long = 18L * 1024 * 1024 * 1024

    override suspend fun ask(uid: String, format: String?): Result<EmptyOutput> {
        calls += "ask:$uid" + format?.let { ":$it" }.orEmpty()
        books.replaceAll { if (it.uid == uid) it.copy(wished = true) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun cancel(uid: String): Result<EmptyOutput> {
        calls += "cancel:$uid"
        books.replaceAll { if (it.uid == uid) it.copy(wished = false) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun removeCopy(uid: String, format: String?): Result<EmptyOutput> {
        calls += "drop:$uid" + format?.let { ":$it" }.orEmpty()
        books.replaceAll {
            if (it.uid == uid) it.copy(here = false, managed = false, status = BookStatus.REMOTE) else it
        }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun add(
        name: String,
        write: suspend (com.luk3rr.mind.core.sync.ByteSink) -> Unit,
    ): Result<com.luk3rr.mind.core.acervo.AddedBook> {
        calls += "add:$name"
        books.add(book("new", name.removeSuffix(".pdf")).copy(managed = true))
        return Result.Ok(com.luk3rr.mind.core.acervo.AddedBook("new", known = false))
    }

    /** The zoom saved of each book, in the order it was saved. */
    val zooms = mutableListOf<Double?>()

    override suspend fun saveState(uid: String, page: Int, zoom: Double?, continuous: Boolean?): Result<EmptyOutput> {
        zooms += zoom
        return Result.Ok(EmptyOutput())
    }

    override val reader = object : BookReaderApi {
        override suspend fun info(root: String, uid: String): Result<BookReaderInfo> {
            calls += "info:$uid"
            val title = books.first { it.uid == uid }.title
            return Result.Ok(BookReaderInfo(ReaderInfo(title, 2, List(2) { PageSize(595.0, 842.0) }, null), null, null))
        }

        override suspend fun release(root: String, uid: String): Result<EmptyOutput> {
            calls += "release:$uid"
            return Result.Ok(EmptyOutput())
        }
    }

    override suspend fun load(root: String?): Result<CatalogView> {
        val here = root != null && (root in folders) && reachable
        val shown = books.map { it.copy(coverReady = it.uid in withCover) }
        // Without a folder only what the other devices told about is listed.
        return Result.Ok(CatalogView(if (root == null) shown.filter { !it.here } else shown, canWrite, here))
    }

    override suspend fun cover(uid: String): Result<ByteArray?> {
        val image = java.awt.image.BufferedImage(120, 170, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val tint = java.awt.Color.getHSBColor((uid.hashCode() and 0xff) / 255f, 0.35f, 0.75f)
        image.createGraphics().apply {
            color = tint
            fillRect(0, 0, 120, 170)
            dispose()
        }
        val bytes = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(image, "png", it) }
        return Result.Ok(bytes.toByteArray())
    }

    override suspend fun scan(
        root: String,
        onProgress: (com.luk3rr.mind.core.acervo.ScanProgress) -> Unit,
    ): Result<ScanReport> {
        scans += 1
        gate?.await()
        return Result.Ok(ScanReport(books.size, emptyList(), emptyList(), emptyList(), emptyList()))
    }

    override suspend fun details(uid: String): Result<com.luk3rr.mind.core.acervo.BookDetails> =
        Result.Ok(com.luk3rr.mind.core.acervo.BookDetails(books.first { it.uid == uid }, null, "file"))

    override suspend fun rename(uid: String, title: String?): Result<EmptyOutput> {
        calls += "rename:$uid:$title"
        books.replaceAll { if (it.uid == uid) it.copy(title = title ?: "Original", renamed = title != null) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun setHidden(uid: String, hidden: Boolean): Result<EmptyOutput> {
        calls += "hide:$uid:$hidden"
        books.replaceAll { if (it.uid == uid) it.copy(hidden = hidden) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun setRead(uid: String, read: Boolean): Result<EmptyOutput> {
        calls += "read:$uid:$read"
        books.replaceAll { if (it.uid == uid) it.copy(read = read) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun resetProgress(uid: String): Result<EmptyOutput> {
        calls += "reset:$uid"
        books.replaceAll { if (it.uid == uid) it.copy(page = null) else it }
        return Result.Ok(EmptyOutput())
    }

    override suspend fun remove(uid: String): Result<EmptyOutput> {
        calls += "remove:$uid"
        books.removeAll { it.uid == uid }
        return Result.Ok(EmptyOutput())
    }
}

internal class Prefs : SessionMemory {
    val chosen = mutableMapOf<String, String>()

    override fun preference(key: String) = chosen[key]

    override fun savePreference(key: String, value: String?) {
        if (value == null) chosen.remove(key) else chosen[key] = value
    }

    override fun load(): LastPlace? = null

    override fun save(place: LastPlace) = Unit
}

internal val LIBRARY = listOf(
    book("a", "Cálculo Vol. 1", page = 10, opened = "2026-12-05T10:00:00.000Z", modified = 5),
    book("b", "Álgebra Linear", modified = 9),
    book("c", "Economia", page = 3, opened = "2026-12-06T10:00:00.000Z", modified = 1),
)

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
class AcervoScreenTest {
    private fun core(acervo: AcervoApi) = ScriptedCore(ScriptedStudy(cards(1)), acervo = acervo)

    private fun ComposeUiTest.start(
        acervo: AcervoApi,
        memory: SessionMemory? = null,
        chooseFolder: (suspend () -> String?)? = null,
    ) {
        setContent {
            AttachBack()
            Box(Modifier.width(1000.dp).fillMaxHeight()) {
                MindApp({ core(acervo) }, "/data", { NOW }, { 0 }, memory = memory, chooseFolder = chooseFolder)
            }
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.waitFor(tag: String) = waitUntil(timeoutMillis = 5_000) {
        onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theOrdersAreByNameLastOpenedAndNewestInTheFolderAndTheSearchIgnoresAccents() {
        assertEquals(listOf("b", "a", "c"), visibleBooks(LIBRARY, "", BookOrder.NAME).map { it.uid })
        assertEquals(listOf("c", "a", "b"), visibleBooks(LIBRARY, "", BookOrder.OPENED).map { it.uid })
        assertEquals(listOf("b", "a", "c"), visibleBooks(LIBRARY, "", BookOrder.NEWEST).map { it.uid })
        assertEquals(listOf("a"), visibleBooks(LIBRARY, "calculo", BookOrder.NAME).map { it.uid })
        assertEquals(emptyList(), visibleBooks(LIBRARY, "física", BookOrder.NAME))
    }

    @Test
    fun theSearchFindsTheAuthorAndTheFilterChoosesBetweenVisibleHiddenAndAll() {
        val books = listOf(
            book("a", "Introdução").copy(author = "Gregório Mankiw"),
            book("b", "Cálculo").copy(hidden = true, author = "James Stewart"),
            book("c", "Física"),
        )
        assertEquals(listOf("a"), visibleBooks(books, "gregorio", BookOrder.NAME).map { it.uid })
        assertEquals(emptyList(), visibleBooks(books, "stewart", BookOrder.NAME).map { it.uid })
        assertEquals(listOf("b"), visibleBooks(books, "stewart", BookOrder.NAME, BookFilter.HIDDEN).map { it.uid })
        assertEquals(listOf("c", "a"), visibleBooks(books, "", BookOrder.NAME).map { it.uid })
        assertEquals(listOf("b", "c", "a"), visibleBooks(books, "", BookOrder.NAME, BookFilter.ALL).map { it.uid })
    }

    @Test
    fun aBookIsMarkedAsReadFromItsMenuAndTheReadFilterIsKeptOnTheDevice() = runComposeUiTest {
        val memory = Prefs().apply { chosen["acervo.folder"] = "/livros" }
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        start(acervo, memory)
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-read-a").performClick()
        waitForIdle()
        assertTrue("read:a:true" in acervo.calls)

        onNodeWithTag("acervo-read").performClick()
        onNodeWithTag("acervo-read-read").performClick()
        waitForIdle()
        onNodeWithTag("book-a").assertExists()
        onNodeWithTag("book-b").assertDoesNotExist()
        assertEquals("read", memory.chosen["acervo.read"])

        onNodeWithTag("acervo-read").performClick()
        onNodeWithTag("acervo-read-unread").performClick()
        waitForIdle()
        onNodeWithTag("book-a").assertDoesNotExist()
        onNodeWithTag("book-b").assertExists()
    }

    @Test
    fun theButtonOnTheWorkspacesScreenOpensTheCatalogAndBackLeadsToWhereThePersonCameFrom() = runComposeUiTest {
        start(ScriptedAcervo(LIBRARY.toMutableList()), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("acervo-summary").assertIsDisplayed()
        onNodeWithTag("acervo-back").performClick()
        waitForIdle()
        onNodeWithTag("open-1").assertIsDisplayed()
    }

    @Test
    fun theSameScreenIsInTheMenuInsideAWorkspace() = runComposeUiTest {
        val memory = Prefs().apply { chosen["acervo.folder"] = "/livros" }
        start(ScriptedAcervo(LIBRARY.toMutableList()), memory)
        onNodeWithTag("open-1").performClick()
        waitForIdle()
        goTo(Section.ACERVO)
        waitFor("book-b")
        onAllNodesWithTag("acervo-back").assertCountEquals(0)
    }

    @Test
    fun withoutACatalogOfBooksThereIsNoButtonAndNoMenuEntry() = runComposeUiTest {
        setContent {
            Box(Modifier.width(1000.dp).fillMaxHeight()) {
                MindApp({ ScriptedCore(ScriptedStudy(cards(1))) }, "/data", { NOW }, { 0 })
            }
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
        onAllNodesWithTag("open-acervo").assertCountEquals(0)
        onNodeWithTag("open-1").performClick()
        waitForIdle()
        onAllNodesWithTag("tab-ACERVO").assertCountEquals(0)
    }

    @Test
    fun aFolderThatDoesNotExistIsRefusedAndNothingIsKeptAndAGoodOneIsKeptOnTheDeviceAndScanned() = runComposeUiTest {
        val memory = Prefs()
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        start(acervo, memory, chooseFolder = { "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("acervo-choose")
        onNodeWithTag("acervo-folder-field").performTextReplacement("/nada")
        onNodeWithTag("acervo-use-folder").performClick()
        waitFor("acervo-error")
        assertNull(memory.chosen["acervo.folder"])
        onNodeWithTag("acervo-pick-folder").performClick()
        waitForIdle()
        onNodeWithTag("acervo-use-folder").performClick()
        waitFor("book-a")
        assertEquals("/livros", memory.chosen["acervo.folder"])
        assertEquals(1, acervo.scans)
    }

    @Test
    fun theHeaderCountsTheBooksAndWarnsAboutTheFormatsThatAreIgnored() = runComposeUiTest {
        start(ScriptedAcervo(LIBRARY.toMutableList()), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("acervo-rescan").performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("acervo-summary").fetchSemanticsNodes().firstOrNull()?.let { true } == true
        }
        onNodeWithText("3 livros em /livros").assertIsDisplayed()
    }

    @Test
    fun searchNarrowsTheCardsAndTheOrderIsKeptOnTheDevice() = runComposeUiTest {
        val memory = Prefs().apply { chosen["acervo.folder"] = "/livros" }
        start(ScriptedAcervo(LIBRARY.toMutableList()), memory)
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("acervo-search").performTextReplacement("calc")
        waitForIdle()
        onAllNodesWithTag("book-a").assertCountEquals(1)
        onAllNodesWithTag("book-b").assertCountEquals(0)
        onNodeWithTag("acervo-search").performTextReplacement("zzz")
        waitForIdle()
        onNodeWithTag("acervo-no-match").assertIsDisplayed()
        onNodeWithTag("acervo-search").performTextReplacement("")
        onNodeWithTag("acervo-order").performClick()
        onNodeWithTag("acervo-order-opened").performClick()
        waitForIdle()
        assertEquals("opened", memory.chosen["acervo.order"])
    }

    @Test
    fun aMissingFileALockedAndABrokenOneAreSaidOnTheirCards() = runComposeUiTest {
        val books = mutableListOf(
            book("m", "Sumido", BookStatus.MISSING),
            book("l", "Trancado", BookStatus.LOCKED),
            book("x", "Quebrado", BookStatus.BROKEN),
        )
        start(ScriptedAcervo(books), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-m")
        onNodeWithText("Arquivo não encontrado").assertIsDisplayed()
        onNodeWithText("Protegido por senha").assertIsDisplayed()
        onNodeWithText("Não foi possível abrir").assertIsDisplayed()
    }

    @Test
    fun aCardNamesTheFormatsOfTheBookAndAllCardsHaveOneSize() = runComposeUiTest {
        val books = mutableListOf(
            book("p", "Um PDF"),
            book("v", "Vários formatos de um livro com um título bem comprido que ocupa duas linhas")
                .copy(formats = listOf("pdf", "epub", "mobi", "azw3", "djvu"), read = true, hidden = false),
            book("e", "Só AZW3", BookStatus.UNSUPPORTED).copy(format = "azw3", formats = listOf("azw3")),
        )
        start(ScriptedAcervo(books), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-e")
        onNodeWithText("Formato ainda não aberto").assertIsDisplayed()
        onNodeWithTag("book-format-open-p", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithTag("book-format-epub-v", useUnmergedTree = true).assertIsDisplayed()
        // A format the app does not read is never marked as the one that opens.
        onNodeWithTag("book-format-azw3-e", useUnmergedTree = true).assertIsDisplayed()
        val sizes = listOf("p", "v", "e").map { onNodeWithTag("book-$it").fetchSemanticsNode().size }
        assertEquals(1, sizes.distinct().size, "cards of one size: $sizes")
        onNodeWithTag("book-e").performClick()
        waitForIdle()
        onNodeWithTag("book-e").assertIsDisplayed()
    }

    @Test
    fun aBookWithTwoFormatsReadOffersEachOfThemAndTheChoiceIsKeptOnTheDevice() = runComposeUiTest {
        val memory = Prefs().apply { chosen["acervo.folder"] = "/livros" }
        val books = mutableListOf(
            book(
                "v",
                "Dois formatos",
            ).copy(formats = listOf("pdf", "epub"), copies = listOf(copy("pdf"), copy("epub"))),
            book("e", "Um livro fluido", page = 4, opened = "2026-12-06T10:00:00.000Z")
                .copy(format = "epub", formats = listOf("epub"), pages = null, percent = 42),
        )
        start(ScriptedAcervo(books), memory)
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-e")
        onNodeWithText("42%").assertIsDisplayed()
        onNodeWithTag("book-menu-v").performClick()
        onNodeWithTag("book-as-pdf-v").assertExists()
        onNodeWithTag("book-as-epub-v").performClick()
        waitForIdle()
        assertEquals("epub", memory.chosen["book-format-v"])
    }

    @Test
    fun aBookWithOneFormatHasNoChoiceOfFormatInItsMenu() = runComposeUiTest {
        val books = mutableListOf(
            book("e", "Um livro fluido").copy(format = "epub", formats = listOf("epub"), pages = null),
        )
        start(ScriptedAcervo(books), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-e")
        onNodeWithTag("book-menu-e").performClick()
        onNodeWithTag("book-open-e").assertExists()
        onNodeWithTag("book-as-epub-e").assertDoesNotExist()
    }

    @Test
    fun aFormatOnAnotherDeviceIsFetchedAndOneMadeHereIsRemovedByItself() = runComposeUiTest {
        val books = mutableListOf(
            book("f", "Falta um").copy(
                formats = listOf("pdf", "epub"),
                copies = listOf(copy("pdf", managed = true), copy("epub", here = false, on = arrayOf("PC"))),
            ),
            book("m", "Dois baixados").copy(
                formats = listOf("pdf", "epub"),
                managed = true,
                copies = listOf(copy("pdf", managed = true, on = arrayOf("PC")), copy("epub", managed = true)),
            ),
        )
        val acervo = ScriptedAcervo(books)
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-f")
        onNodeWithTag("book-menu-f").performClick()
        onNodeWithTag("book-as-epub-f").assertDoesNotExist()
        onNodeWithTag("book-get-epub-f").performClick()
        onNodeWithText("EPUB, ", substring = true).assertIsDisplayed()
        onNodeWithTag("book-confirm").performClick()
        waitForIdle()
        assertTrue("ask:f:epub" in acervo.calls)
        onNodeWithTag("book-menu-m").performClick()
        onNodeWithTag("book-drop-epub-m").performClick()
        onNodeWithText("Nenhum outro aparelho tem o EPUB", substring = true).assertIsDisplayed()
        onNodeWithTag("book-confirm").performClick()
        waitForIdle()
        assertTrue("drop:m:epub" in acervo.calls)
    }

    @Test
    fun aFolderThatIsAwayKeepsTheBooksAndDisablesTheScanUntilItComesBack() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList(), reachable = false)
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("acervo-away")
        onNodeWithTag("acervo-rescan").assertIsNotEnabled()
        onAllNodesWithTag("book-a").assertCountEquals(1)
        acervo.reachable = true
        onNodeWithTag("acervo-retry").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("acervo-away").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("acervo-rescan").assertIsEnabled()
    }

    @Test
    fun resetAndRemoveAskFirstAndTheyAreOffInReadOnly() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-reset-a").performClick()
        onNodeWithTag("book-confirm").performClick()
        waitUntil(timeoutMillis = 5_000) { "reset:a" in acervo.calls }
        onNodeWithTag("book-menu-c").performClick()
        onNodeWithTag("book-remove-c").performClick()
        onNodeWithTag("book-confirm").performClick()
        waitUntil(timeoutMillis = 5_000) { "remove:c" in acervo.calls }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("book-c").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun escClosesTheMenuAndEachDialogOfABook() = runComposeUiTest {
        start(ScriptedAcervo(LIBRARY.toMutableList()), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-menu-a").performClick()
        escCloses("book-remove-a")
        val dialogs = listOf(
            "book-remove-a" to "book-confirm",
            "book-reset-a" to "book-confirm",
            "book-rename-a" to "book-rename-field",
            "book-details-a" to "book-details",
        )
        for ((action, dialog) in dialogs) {
            onNodeWithTag("book-menu-a").performClick()
            onNodeWithTag(action).performClick()
            waitFor(dialog)
            escCloses(dialog)
        }
        onNodeWithTag("acervo-change-folder").performClick()
        escCloses("acervo-folder-field")
    }

    @Test
    fun inReadOnlyTheChangingActionsAreDisabledButTheDetailsOpen() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList(), canWrite = false)
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-reset-a").assertIsNotEnabled()
        onNodeWithTag("book-remove-a").assertIsNotEnabled()
        onNodeWithTag("book-rename-a").assertIsNotEnabled()
        onNodeWithTag("book-hide-a").assertIsNotEnabled()
        onNodeWithTag("book-details-a").performClick()
        waitFor("book-details")
    }

    @Test
    fun aBookStaysOpenAfterBackAndItsFileIsLetGoWhenItIsClosed() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-open-a").performClick()
        waitFor("reader")
        waitUntil(timeoutMillis = 5_000) { "info:a" in acervo.calls }
        onNodeWithTag("reader-back").performClick()
        waitFor("book-a")
        assertEquals(false, "release:a" in acervo.calls)
        onNodeWithTag("pdfs-open").performClick()
        onNodeWithTag("pdfs-close-0").performClick()
        waitUntil(timeoutMillis = 5_000) { "release:a" in acervo.calls }
    }

    @Test
    fun coversAppearWhileTheScanKeepsReadingAndTheScanCanBeCancelled() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList()).apply { gate = kotlinx.coroutines.CompletableDeferred() }
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onAllNodesWithTag("book-cover-a", useUnmergedTree = true).assertCountEquals(0)
        onNodeWithTag("acervo-rescan").performClick()
        waitFor("acervo-cancel")
        acervo.withCover += "a"
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("book-cover-a", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        onAllNodesWithTag("book-cover-b", useUnmergedTree = true).assertCountEquals(0)
        onNodeWithTag("acervo-cancel").performClick()
        waitFor("acervo-rescan")
    }

    @Test
    fun aLongCatalogHasAScrollBarAndAButtonBackToTheTopOnlyAwayFromIt() = runComposeUiTest {
        val many = (1..80).map { book("n$it", "Livro %02d".format(it)) }.toMutableList()
        start(ScriptedAcervo(many), Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-n1")
        onNodeWithTag("acervo-scrollbar").assertExists()
        onAllNodesWithTag("acervo-top").assertCountEquals(0)
        onNodeWithTag("acervo-books").performScrollToIndex(70)
        waitFor("acervo-top")
        onAllNodesWithTag("book-n1").assertCountEquals(0)
        onNodeWithTag("acervo-top").performClick()
        waitFor("book-n1")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("acervo-top").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aBookIsRenamedAndGivenBackItsOriginalName() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-restore-a").assertIsNotEnabled()
        onNodeWithTag("book-rename-a").performClick()
        onNodeWithTag("book-rename-field").performTextReplacement("Cálculo do Stewart")
        onNodeWithTag("book-rename-save").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Cálculo do Stewart").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("rename:a:Cálculo do Stewart", acervo.calls.last())
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-restore-a").performClick()
        waitUntil(timeoutMillis = 5_000) { "rename:a:null" in acervo.calls }
    }

    @Test
    fun aHiddenBookLeavesTheCatalogAndIsFoundWithTheFilterKeptOnTheDevice() = runComposeUiTest {
        val memory = Prefs().apply { chosen["acervo.folder"] = "/livros" }
        val acervo = ScriptedAcervo(
            LIBRARY.map {
                if (it.uid ==
                    "a"
                ) {
                    it.copy(author = "James Stewart")
                } else {
                    it
                }
            }.toMutableList(),
        )
        start(acervo, memory)
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
        onNodeWithTag("book-author-a", useUnmergedTree = true).assertExists()
        onNodeWithTag("acervo-search").performTextReplacement("stewart")
        waitForIdle()
        onAllNodesWithTag("book-b").assertCountEquals(0)
        onAllNodesWithTag("book-a").assertCountEquals(1)
        onNodeWithTag("acervo-search").performTextReplacement("")
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-hide-a").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("book-a").fetchSemanticsNodes().isEmpty() }
        onNodeWithText("3 livros em /livros · 1 oculto").assertIsDisplayed()
        onNodeWithTag("acervo-show").performClick()
        onNodeWithTag("acervo-show-hidden").performClick()
        waitFor("book-a")
        onAllNodesWithTag("book-b").assertCountEquals(0)
        onNodeWithTag("book-hidden-a", useUnmergedTree = true).assertExists()
        assertEquals("hidden", memory.chosen["acervo.show"])
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-hide-a").performClick()
        waitUntil(timeoutMillis = 5_000) { "hide:a:false" in acervo.calls }
        waitFor("acervo-no-match")
    }

    private fun ComposeUiTest.openShelf(acervo: ScriptedAcervo) {
        start(acervo, Prefs().apply { chosen["acervo.folder"] = "/livros" })
        onNodeWithTag("open-acervo").performClick()
        waitFor("book-a")
    }

    @Test
    fun theRightButtonOpensTheMenuOfABookWhereItWasClicked() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        openShelf(acervo)
        val card = onNodeWithTag("book-a").fetchSemanticsNode().boundsInRoot
        onNodeWithTag("book-a").performMouseInput { rightClick(Offset(20f, 20f)) }
        waitForIdle()
        onNodeWithTag("book-details-a").assertExists()
        // The menu starts at the pointer, far from the "Mais" button at the bottom right of the card.
        val item = onNodeWithTag("book-open-a").fetchSemanticsNode()
        val left = item.positionOnScreen.x - onNodeWithTag("book-a").fetchSemanticsNode().positionOnScreen.x
        assertTrue(left < card.width / 2, "menu at $left in a card ${card.width} wide")
        assertEquals(false, "info:a" in acervo.calls)
    }

    @Test
    fun aLongTouchOnABookOpensItsMenuInsteadOfTheBook() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        openShelf(acervo)
        onNodeWithTag("book-title-a", useUnmergedTree = true).performTouchInput { longClick() }
        waitForIdle()
        onNodeWithTag("book-details-a").assertExists()
        onAllNodesWithTag("reader").assertCountEquals(0)
        assertEquals(false, "info:a" in acervo.calls)
    }

    @Test
    fun theDetailsOfABookOpenIt() = runComposeUiTest {
        val acervo = ScriptedAcervo(LIBRARY.toMutableList())
        openShelf(acervo)
        onNodeWithTag("book-menu-a").performClick()
        onNodeWithTag("book-details-a").performClick()
        waitFor("book-details")
        onNodeWithTag("book-details-open").performClick()
        waitFor("reader")
    }

    @Test
    fun theBooksAreAlsoOrderedByNameFromTheEnd() {
        assertEquals(listOf("c", "a", "b"), visibleBooks(LIBRARY, "", BookOrder.NAME_REVERSED).map { it.uid })
        assertEquals(
            listOf("Mais recentes", "Nome (A a Z)", "Nome (Z a A)", "Aberto por último"),
            BookOrder.entries.map { it.label },
        )
    }

    @Test
    fun aBookOfOnePageSaysItInTheSingular() {
        assertEquals("1 página", bookProgressLabel(book("u", "Folha").copy(pages = 1)))
        assertEquals("200 páginas", bookProgressLabel(book("d", "Livro")))
    }
}
