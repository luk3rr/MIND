/*
 * Filename: AcervoExchangeTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.store.AcervoRows
import com.luk3rr.mind.core.store.AcervoStore
import com.luk3rr.mind.core.store.AcervoWriter
import com.luk3rr.mind.core.store.BookCopyRow
import com.luk3rr.mind.core.store.BookFileRow
import com.luk3rr.mind.core.store.BookFormatRow
import com.luk3rr.mind.core.store.BookPositionRow
import com.luk3rr.mind.core.store.BookRow
import com.luk3rr.mind.core.store.BookStateRow
import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.data.BundledStoreFactory
import com.luk3rr.mind.data.SYNC_BACKUPS
import com.luk3rr.mind.data.scratchFolder
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SEEDS = 24
private const val STEPS = 100
private const val EXCHANGE_ONE_IN = 8
private const val MAX_ROUNDS = 20
private const val AT = "2026-12-09T10:00:00.000Z"
private const val SHELF_START = 1_773_154_800_000L
private const val LARGE = 5_000

private fun setting(name: String, otherwise: Int) = System.getenv(name)?.toIntOrNull() ?: otherwise

/** A fictitious `acervo.db` in a data folder of its own, with its own writer and clock. */
@Suppress("TooManyFunctions") // the exchange of one device and the things done on it
private class Shelf(root: File, val name: String) {
    val dir = File(root, name)
    var now = SHELF_START
    private val factory = BundledStoreFactory { now }
    private var made = 0

    init {
        dir.mkdirs()
        runBlocking { factory.createAcervo(dir.path, AT) }
    }

    private fun <T> opened(block: suspend (AcervoStore) -> T): T =
        runBlocking { factory.openAcervo(dir.path, writable = true).use { block(it) } }

    fun <T> exchange(block: (ChangeLog) -> T): T = opened { (it as ExchangingStore).exchanging(block) }

    fun write(block: AcervoWriter.() -> Unit) {
        exchange { it.head() }
        now += 1_000
        opened { it.write(now, block) }
    }

    fun rows(): AcervoRows = opened { it.rows() }

    fun pull(other: Shelf): Merged {
        val mine = exchange { it.head() }
        val theirs = other.exchange { it.head() }
        val since = exchange { it.resume(theirs) }
        val batch = other.exchange { it.export(since, mine.writer) }
        val merged = exchange { it.merge(batch) }
        if (merged is Merged.Whole) other.exchange { it.noteSeen(mine.logId, batch.upTo) }
        return merged
    }

    fun readingSeconds(): List<Int> = opened { store -> store.sessions("").map { it.seconds }.sorted() }

    /** The id on this device of the interval of [book] that lasted [seconds]. */
    fun sessionId(book: String, seconds: Int): Long =
        opened { store -> store.sessions("").single { it.bookUid == book && it.seconds == seconds }.id }

    fun content(): List<String> = exchange { it.export(null, "") }.changes
        .map { "${it.entity} ${it.uid} ${it.stamp} ${it.device} ${it.values.toSortedMap()}" }
        .sorted()

    /** One thing a person or a scan does, drawn at random; devices often touch the same books. */
    fun act(random: Random) {
        val books = rows().books.filter { !it.deleted }.map { it.uid }.sorted()
        val uid = books.randomOrNull(random)
        when (random.nextInt(8)) {
            0 -> "$name-${++made}".let { id ->
                write { insertBook(BookRow(id, "$id.pdf", "pdf", id, null, AT, deleted = false)) }
            }

            1 -> uid?.let { read(random, it) }

            2 -> uid?.let { write { renameBook(it, "Name ${random.nextInt(4)}") } }

            3, 4 -> uid?.let { mark(random, it) }

            5 -> uid?.let { describe(random, it) }

            6 -> uid?.let { format(random, it) }

            else -> remove(random, uid)
        }
    }

    private fun remove(random: Random, uid: String?) {
        if (uid != null && random.nextInt(4) == 0) write { deleteBook(uid, AT) }
    }

    /** A format of a book comes, goes or changes, and the person gets further in it. */
    private fun format(random: Random, uid: String) = write {
        val format = listOf("epub", "mobi").random(random)
        if (random.nextBoolean()) {
            val gone = AT.takeIf { random.nextInt(3) == 0 }
            saveFormat(BookFormatRow(uid, format, random.nextLong(1, 9), "h${random.nextInt(3)}", "a.$format", gone))
            saveOpening(uid, format)
        } else {
            savePosition(BookPositionRow(uid, format, random.nextInt(9), random.nextInt(99), random.nextDouble()))
        }
    }

    private fun mark(random: Random, uid: String) = write {
        when (random.nextInt(3)) {
            0 -> hideBook(uid, random.nextBoolean())
            1 -> saveRead(uid, random.nextBoolean())
            else -> saveCopy(BookCopyRow(uid, name, name, AT, deleted = random.nextBoolean()))
        }
    }

    private fun read(random: Random, uid: String) {
        val state = BookStateRow(uid, random.nextInt(1, 50), null, random.nextBoolean(), AT)
        write { saveState(state) }
    }

    private fun describe(random: Random, uid: String) {
        val hash = "h${random.nextInt(3)}"
        write { describeBook(uid, random.nextLong(1, 9), random.nextInt(1, 9), hash, "png") }
    }
}

private fun settle(devices: List<Shelf>) {
    repeat(MAX_ROUNDS) {
        var changed = false
        for (one in devices) {
            for (other in devices - one) {
                val merged = one.pull(other)
                check(merged is Merged.Whole) { "left waiting: $merged" }
                changed = changed || merged.applied.isNotEmpty()
            }
        }
        if (!changed) return
    }
    error("the devices never agreed")
}

/** The catalog exchanged between devices, over real databases in folders that are removed after each test. */
class AcervoExchangeTest {
    private val root = scratchFolder("mind-acervo-exchange")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    @Test
    fun aBookItsProgressAndItsCopiesReachTheOtherDeviceAndTheFilesStayWhereTheyAre() {
        val pc = Shelf(root, "pc")
        val tablet = Shelf(root, "tablet")
        pc.write {
            insertBook(BookRow("b1", "autores/livro.pdf", "pdf", "Um livro", "hash", AT, deleted = false))
            describeBook("b1", 100, 9, "cover", "jpg")
            saveState(BookStateRow("b1", 7, 1.5, true, AT))
            saveFile(BookFileRow("b1", 100, 5, "ok", 9, "c.jpg", "file", AT, "autores/livro.pdf", "hash"))
            saveCopy(BookCopyRow("b1", "pc", "PC", AT))
            saveCopy(BookCopyRow("b1", "pc", "PC", AT, format = "epub"))
            saveFormat(BookFormatRow("b1", "epub", 50, "epub-hash", "livro.epub"))
            savePosition(BookPositionRow("b1", "epub", 2, 30, 0.25))
            saveWish("other", AT)
        }
        tablet.pull(pc)
        val there = tablet.rows()
        assertEquals(pc.rows().books, there.books)
        assertEquals(pc.rows().states, there.states)
        assertEquals(pc.rows().copies, there.copies)
        assertEquals(2, there.copies.size)
        assertEquals(pc.rows().formats, there.formats)
        assertEquals(pc.rows().positions, there.positions)
        assertTrue(there.files.isEmpty() && there.wishes.isEmpty())
    }

    @Test
    fun theTimeOfReadingAddsUpAndADeletedIntervalStaysDeleted() {
        val pc = Shelf(root, "pc")
        val tablet = Shelf(root, "tablet")
        pc.write { updateSession(insertSession("s1", "b1", AT, "2026-12-09"), AT, 60) }
        tablet.write { updateSession(insertSession("s2", "b1", AT, "2026-12-09"), AT, 90) }
        settle(listOf(pc, tablet))
        assertEquals(listOf(60, 90), pc.readingSeconds())
        assertEquals(listOf(60, 90), tablet.readingSeconds())
        // The tablet writes the interval later than the removal, and the removal still wins.
        val removed = pc.sessionId("b1", 60)
        val written = tablet.sessionId("b1", 60)
        pc.write { deleteSession(removed, AT) }
        tablet.now = pc.now + 5_000
        tablet.write { updateSession(written, AT, 600) }
        settle(listOf(pc, tablet))
        assertEquals(listOf(90), pc.readingSeconds())
        assertEquals(listOf(90), tablet.readingSeconds())
    }

    @Test
    fun theLaterReadingWinsAndARemovedBookStaysRemoved() {
        val pc = Shelf(root, "pc")
        val tablet = Shelf(root, "tablet")
        pc.write { insertBook(BookRow("b1", "a.pdf", "pdf", "A", null, AT, deleted = false)) }
        tablet.pull(pc)
        pc.write { saveState(BookStateRow("b1", 3, null, null, AT)) }
        tablet.now = pc.now + 5_000
        tablet.write { saveState(BookStateRow("b1", 30, null, null, AT)) }
        settle(listOf(pc, tablet))
        assertEquals(30, pc.rows().states.single().page)
        pc.write { deleteBook("b1", AT) }
        tablet.now = pc.now + 5_000
        tablet.write { renameBook("b1", "later than the removal") }
        settle(listOf(pc, tablet))
        assertTrue(pc.rows().books.single().deleted && tablet.rows().books.single().deleted)
        assertTrue(File(pc.dir, SYNC_BACKUPS).listFiles().orEmpty().isNotEmpty())
    }

    @Test
    fun threeDevicesThatDoAnythingInAnyOrderEndUpWithTheSameCatalog() {
        repeat(setting("MIND_SWEEP_SEEDS", SEEDS)) { seed ->
            val random = Random(seed)
            val devices = listOf("a", "b", "c").map { Shelf(root, "$seed-$it") }
            repeat(setting("MIND_SWEEP_STEPS", STEPS)) {
                devices.random(random).act(random)
                if (random.nextInt(EXCHANGE_ONE_IN) == 0) {
                    val (one, other) = devices.shuffled(random)
                    one.pull(other)
                }
            }
            settle(devices)
            val first = devices.first().content()
            devices.drop(1).forEach { assertEquals(first, it.content(), "seed $seed") }
        }
    }

    @Test
    fun aLargeCatalogIsReadAsItWasWritten() {
        val pc = Shelf(root, "pc")
        pc.write {
            repeat(LARGE) {
                val uid = "b${it.toString().padStart(5, '0')}"
                insertBook(BookRow(uid, "$uid.pdf", "pdf", uid, null, AT, deleted = false))
                saveFile(BookFileRow(uid, 100, 5, "ok", 9, null, "file", AT, "$uid.pdf"))
                saveCopy(BookCopyRow(uid, "pc", "PC", AT))
            }
        }
        val started = System.nanoTime()
        val rows = pc.rows()
        val millis = (System.nanoTime() - started) / 1_000_000
        assertEquals(LARGE, rows.books.size)
        assertEquals(LARGE, rows.files.size)
        assertEquals(LARGE, rows.copies.size)
        println("catalog of $LARGE books read in $millis ms")
    }
}
