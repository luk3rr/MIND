/*
 * Filename: CollectionsExchangeTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.core.sync.ChangeLog
import com.luk3rr.mind.core.sync.ExchangingStore
import com.luk3rr.mind.core.sync.LOST_PER_KIND
import com.luk3rr.mind.core.sync.Merged
import com.luk3rr.mind.core.sync.Restoration
import com.luk3rr.mind.core.sync.RestoreRefusal
import com.luk3rr.mind.data.BundledStoreFactory
import com.luk3rr.mind.data.Columns
import com.luk3rr.mind.data.SYNC_BACKUPS
import com.luk3rr.mind.data.collectionRows
import com.luk3rr.mind.data.readOnlyDriver
import com.luk3rr.mind.data.rows
import com.luk3rr.mind.data.scratchFolder
import com.luk3rr.mind.data.writableDriver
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
private const val APPLIED_AT = "2026-03-10T12:00:00.000Z"
private const val AT = "'$APPLIED_AT'"
private const val COLLECTION_START = 1_773_154_800_000L

private fun setting(name: String, otherwise: Int) = System.getenv(name)?.toIntOrNull() ?: otherwise

/** A fictitious `collections.db` in a data folder of its own, with its own writer and clock. */
private class Collector(root: File, val name: String) {
    val dir = File(root, name)
    var now = COLLECTION_START
    private val factory = BundledStoreFactory { now }
    private var made = 0

    init {
        dir.mkdirs()
        runBlocking { factory.createCollections(dir.path, APPLIED_AT) }
    }

    fun <T> exchange(block: (ChangeLog) -> T): T = runBlocking {
        factory.openCollections(dir.path, writable = true).use { (it as ExchangingStore).exchanging(block) }
    }

    /** Writes as the app does: the statements are changes of this device, at its time. */
    fun sql(vararg statements: String) {
        exchange { it.head() }
        now += 1_000
        writableDriver(File(dir, "collections.db").path).use { driver ->
            driver.execute(null, "UPDATE writer SET now_ms = $now", 0)
            statements.forEach { driver.execute(null, it, 0) }
        }
    }

    fun texts(query: String): List<String?> = readOnlyDriver(File(dir, "collections.db").path).use { driver ->
        driver.rows(query) { Columns(it).text() }
    }

    fun live(): List<String?> = texts("SELECT name FROM collection WHERE deleted_at IS NULL ORDER BY name")

    fun pull(other: Collector): Merged {
        val mine = exchange { it.head() }
        val theirs = other.exchange { it.head() }
        val since = exchange { it.resume(theirs) }
        val batch = other.exchange { it.export(since, mine.writer) }
        val merged = exchange { it.merge(batch) }
        if (merged is Merged.Whole) other.exchange { it.noteSeen(mine.logId, batch.upTo) }
        return merged
    }

    fun content(): List<String> = exchange { it.export(null, "") }.changes
        .map { "${it.entity} ${it.uid} ${it.stamp} ${it.device} ${it.values.toSortedMap()}" }
        .sorted()

    /** The collections as the app reads them: the live ones with the workspaces in each. */
    fun read(): List<String> = readOnlyDriver(File(dir, "collections.db").path).use { driver ->
        val rows = driver.collectionRows()
        rows.collections.filter { !it.deleted }.map { collection ->
            val inside = rows.links.filter { it.collectionUid == collection.uid && !it.deleted }
                .map { it.workspaceUid }.sorted()
            "${collection.name.lowercase()}=$inside"
        }.sorted()
    }

    private fun fresh() = "$name-${++made}"

    private fun Random.of(table: String): String? =
        texts("SELECT uid FROM $table WHERE deleted_at IS NULL ORDER BY uid").randomOrNull(this)

    /** One thing a person does, drawn at random among those that make sense in this copy; names often collide. */
    fun act(random: Random) {
        val collection = random.of("collection")
        val word = "Name ${random.nextInt(4)}".let { if (random.nextBoolean()) it.uppercase() else it }
        val workspace = "w${random.nextInt(3)}"
        when (random.nextInt(5)) {
            0 -> if (live().none { it?.lowercase() == word.lowercase() }) {
                sql("INSERT INTO collection (uid, name, created_at) VALUES ('${fresh()}', '$word', $AT)")
            }

            1 -> collection?.let { id ->
                if (live().none { it?.lowercase() == word.lowercase() }) {
                    sql("UPDATE collection SET name = '$word' WHERE uid = '$id'")
                }
            }

            2 -> collection?.let { sql("UPDATE collection SET deleted_at = $AT WHERE uid = '$it'") }

            else -> collection?.let {
                val gone = if (random.nextBoolean()) "NULL" else AT
                sql(
                    "INSERT INTO collection_workspace (uid, collection_uid, workspace_uid, created_at, deleted_at) " +
                        "VALUES ('$it:$workspace', '$it', '$workspace', $AT, $gone) " +
                        "ON CONFLICT (uid) DO UPDATE SET deleted_at = excluded.deleted_at",
                )
            }
        }
    }
}

private fun settle(devices: List<Collector>) {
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
    error("the collections never stopped changing")
}

@Suppress("TooManyFunctions")
class CollectionsExchangeTest {
    private val root = scratchFolder("mind-collections-exchange")

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun made(name: String, vararg collections: String): Collector = Collector(root, name).also { device ->
        collections.forEach {
            device.sql("INSERT INTO collection (uid, name, created_at) VALUES ('$it', '${it.uppercase()}', $AT)")
        }
    }

    @Test
    fun theRulesCoverEveryColumnOfTheTables() {
        val device = Collector(root, "schema")
        for (rules in COLLECTIONS_RULES) {
            val columns = device.texts("SELECT name FROM pragma_table_info('${rules.table}')").toSet()
            assertEquals(columns - "uid", rules.columns.map { it.name }.toSet(), rules.table)
        }
    }

    @Test
    fun aCollectionAndItsWorkspacesArriveAtTheOtherDevice() {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql(
            "INSERT INTO collection (uid, name, created_at) VALUES ('c1', 'Concurso', $AT)",
            "INSERT INTO collection_workspace (uid, collection_uid, workspace_uid, created_at) " +
                "VALUES ('c1:w1', 'c1', 'w1', $AT)",
        )
        assertTrue(b.pull(a) is Merged.Whole)
        assertEquals(a.read(), b.read())
        assertEquals(listOf("concurso=[w1]"), b.read())
        val again = b.pull(a)
        assertTrue(again is Merged.Whole && again.applied.isEmpty(), "repeating changes nothing")
    }

    @Test
    fun twoCollectionsOfTheSameNameBecomeOneAndKeepWhatWasPutInBoth() {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql(
            "INSERT INTO collection (uid, name, created_at) VALUES ('a-1', 'Concurso', $AT)",
            "INSERT INTO collection_workspace (uid, collection_uid, workspace_uid, created_at) " +
                "VALUES ('a-1:w1', 'a-1', 'w1', $AT)",
        )
        b.sql(
            "INSERT INTO collection (uid, name, created_at) VALUES ('b-1', 'concurso', $AT)",
            "INSERT INTO collection_workspace (uid, collection_uid, workspace_uid, created_at) " +
                "VALUES ('b-1:w2', 'b-1', 'w2', $AT)",
        )
        settle(listOf(a, b))
        assertEquals(1, a.live().size)
        assertEquals(a.read(), b.read())
        assertEquals(listOf("[w1, w2]"), a.read().map { it.substringAfter('=') })
        assertEquals(a.content(), b.content())
    }

    @Test
    fun whatWasDeletedStaysDeletedAndACopyIsKeptBeforeReplacing() {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql("INSERT INTO collection (uid, name, created_at) VALUES ('c1', 'Concurso', $AT)")
        b.pull(a)
        assertTrue(File(b.dir, SYNC_BACKUPS).list().isNullOrEmpty(), "only new rows replace nothing")
        a.sql("UPDATE collection SET deleted_at = $AT WHERE uid = 'c1'")
        b.now += 100_000
        b.sql("UPDATE collection SET name = 'Concurso 2' WHERE uid = 'c1'")
        settle(listOf(a, b))
        assertEquals(emptyList(), b.live())
        assertEquals(a.content(), b.content())
        assertTrue(File(b.dir, SYNC_BACKUPS).list().orEmpty().any { it.startsWith("collections-") })
    }

    @Test
    fun theLatestChangeToAWorkspaceInACollectionWins() {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql(
            "INSERT INTO collection (uid, name, created_at) VALUES ('c1', 'Concurso', $AT)",
            "INSERT INTO collection_workspace (uid, collection_uid, workspace_uid, created_at) " +
                "VALUES ('c1:w1', 'c1', 'w1', $AT)",
        )
        b.pull(a)
        b.now += 50_000
        b.sql("UPDATE collection_workspace SET deleted_at = $AT WHERE uid = 'c1:w1'")
        settle(listOf(a, b))
        assertEquals(listOf("concurso=[]"), a.read())
        assertEquals(a.read(), b.read())
    }

    @Test
    fun threeCollectionsEndEqualWhateverIsDoneAndInWhateverOrderTheyMeet() {
        for (seed in 1..setting("MIND_SWEEP_SEEDS", SEEDS)) {
            val folder = File(root, "seed$seed")
            val random = Random(seed)
            val devices = List(3) { Collector(folder, "d$it") }
            repeat(setting("MIND_SWEEP_STEPS", STEPS)) {
                if (random.nextInt(EXCHANGE_ONE_IN) == 0) {
                    val (one, other) = devices.shuffled(random)
                    val merged = one.pull(other)
                    assertTrue(merged is Merged.Whole, "seed $seed: $merged")
                } else {
                    devices.random(random).act(random)
                }
            }
            settle(devices)
            val first = devices.first().content()
            devices.drop(1).forEach { assertEquals(first, it.content(), "seed $seed, ${it.name}") }
            val read = devices.first().read()
            devices.drop(1).forEach { assertEquals(read, it.read(), "seed $seed, as read, ${it.name}") }
            assertEquals(
                read.map {
                    it.substringBefore('=')
                }.distinct(),
                read.map { it.substringBefore('=') },
                "seed $seed: one live collection per name",
            )
            folder.deleteRecursively()
        }
    }

    @Test
    fun theVersionThatLostIsListedWithWhatIsThereNowNewestFirst() {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql("INSERT INTO collection (uid, name, created_at) VALUES ('c1', 'Concurso', $AT)")
        b.pull(a)
        b.sql("UPDATE collection SET name = 'Concurso do b' WHERE uid = 'c1'")
        a.now += 100_000
        a.sql("UPDATE collection SET name = 'Concurso do a' WHERE uid = 'c1'")
        settle(listOf(a, b))

        // The version that lost is set aside once, by whichever device met it when it was not known to the other.
        val lost = (a.exchange { it.lost() } + b.exchange { it.lost() }).single()
        assertEquals("Concurso do b", lost.version.values["name"]?.toString()?.trim('"'))
        assertEquals("Concurso do a", lost.current?.values?.get("name")?.toString()?.trim('"'))
    }

    @Test
    fun onlyTheNewestHundredLostVersionsOfAKindStay() {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql("INSERT INTO collection (uid, name, created_at) VALUES ('c1', 'Start', $AT)")
        b.pull(a)
        repeat(LOST_PER_KIND + 5) {
            b.sql("UPDATE collection SET name = 'b$it' WHERE uid = 'c1'")
            a.now += 100_000
            b.now = a.now + 1
            a.sql("UPDATE collection SET name = 'a$it' WHERE uid = 'c1'")
            b.pull(a)
            a.pull(b)
        }
        // Which device set the versions aside depends on who met them first; either keeps at most the newest hundred.
        val lost = listOf(a, b).map { device -> device.exchange { log -> log.lost(LOST_PER_KIND * 3) } }
            .maxBy { it.size }
        assertEquals(LOST_PER_KIND, lost.size)
        assertEquals(lost.sortedByDescending { it.replacedAtMs }.map { it.replacedAtMs }, lost.map { it.replacedAtMs })
    }

    /** Two devices that renamed the collection `c1` at the same time; the one with the later change wins. */
    private fun conflict(): Pair<Collector, Collector> {
        val a = Collector(root, "a")
        val b = Collector(root, "b")
        a.sql("INSERT INTO collection (uid, name, created_at) VALUES ('c1', 'Concurso', $AT)")
        b.pull(a)
        b.sql("UPDATE collection SET name = 'Concurso do b' WHERE uid = 'c1'")
        a.now += 100_000
        a.sql("UPDATE collection SET name = 'Concurso do a' WHERE uid = 'c1'")
        settle(listOf(a, b))
        return a to b
    }

    private fun Collector.lostOnes() = exchange { it.lost() }

    @Test
    fun aLostVersionComesBackAsANewChangeThatWinsOnEveryDevice() {
        val (a, b) = conflict()
        val holder = listOf(a, b).first { it.lostOnes().isNotEmpty() }
        val lost = holder.lostOnes().single()

        val done = holder.exchange { it.restore("collection", "c1", lost.replacedAtMs) }

        assertEquals(Restoration.Done, done)
        assertEquals(listOf<String?>("Concurso do b"), holder.live())
        assertTrue(File(holder.dir, SYNC_BACKUPS).list().orEmpty().any { it.startsWith("collections-") })
        // What was valid until then is the one set aside now, and the restored one is not listed twice.
        val after = holder.lostOnes().map { it.version.values["name"]?.toString()?.trim('"') }
        assertEquals(listOf("Concurso do a"), after)
        settle(listOf(a, b))
        assertEquals(listOf<String?>("Concurso do b"), a.live())
        assertEquals(a.content(), b.content())
    }

    @Test
    fun aRestoredNameThatAnotherLiveCollectionHasIsRefusedAndNothingChanges() {
        val (a, b) = conflict()
        val holder = listOf(a, b).first { it.lostOnes().isNotEmpty() }
        val lost = holder.lostOnes().single()
        holder.sql("INSERT INTO collection (uid, name, created_at) VALUES ('c2', 'Concurso do b', $AT)")
        val before = holder.content()

        val refused = holder.exchange { it.restore("collection", "c1", lost.replacedAtMs) }

        assertEquals(Restoration.Refused(RestoreRefusal.NAME_TAKEN, "Concurso do b"), refused)
        assertEquals(before, holder.content())
        assertEquals(1, holder.lostOnes().size)
    }

    @Test
    fun aVersionOfADeletedRowIsNotBroughtBack() {
        val (a, b) = conflict()
        val holder = listOf(a, b).first { it.lostOnes().isNotEmpty() }
        val lost = holder.lostOnes().single()
        holder.sql("UPDATE collection SET deleted_at = $AT WHERE uid = 'c1'")

        val refused = holder.exchange { it.restore("collection", "c1", lost.replacedAtMs) }

        assertEquals(Restoration.Refused(RestoreRefusal.DELETED), refused)
    }

    @Test
    fun aVersionThatIsNotListedAnyMoreIsRefused() {
        val (a, b) = conflict()
        val holder = listOf(a, b).first { it.lostOnes().isNotEmpty() }
        val refused = holder.exchange { it.restore("collection", "c1", 1L) }
        assertEquals(Restoration.Refused(RestoreRefusal.GONE), refused)
    }
}
