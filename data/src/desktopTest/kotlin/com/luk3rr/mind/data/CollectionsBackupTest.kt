/*
 * Filename: CollectionsBackupTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.collections.CollectionsCounts
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.store.StoreFactory
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val START = 1_773_154_800_000L
private const val DAY_MS = 86_400_000L
private const val KEPT = 5

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private fun sourceOf(bytes: ByteArray) = object : ByteSource {
    private val input = ByteArrayInputStream(bytes)

    override suspend fun read(buffer: ByteArray): Int = input.read(buffer)

    override fun close() = Unit
}

private class CollectionsWritten : ByteSink {
    val out = ByteArrayOutputStream()

    override suspend fun write(bytes: ByteArray, length: Int) = out.write(bytes, 0, length)
}

private fun zipOf(members: Map<String, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        members.forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

private fun unzip(file: File): Map<String, ByteArray> = ZipFile(file).use { zip ->
    zip.entries().asSequence().associate { entry -> entry.name to zip.getInputStream(entry).use { it.readBytes() } }
}

/** The backup of the collections over real files, in folders of their own that are removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour, and what they share
class CollectionsBackupTest {
    private val root = scratchFolder("mind-collections-backup")
    private var now = START

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun core(dir: File): CoreApi = MindCore.open(dir.absolutePath, { now }, { 0 })

    private suspend fun folder(name: String): Pair<File, CoreApi> {
        val dir = File(root, name)
        val core = core(dir)
        core.dataFolder.start().data()
        return dir to core
    }

    private fun CoreApi.close() = (this as AutoCloseable).close()

    private suspend fun CoreApi.exported(): ByteArray =
        CollectionsWritten().also { collections.exportBackup(it).data() }.out.toByteArray()

    private suspend fun CoreApi.names() = collections.load().data().collections.map { it.name }

    private suspend fun CoreApi.workspace(name: String) = workspaces.create(WorkspaceCreateInput(name)).data().id

    /** Two collections, with a workspace in each (one in both). */
    private suspend fun CoreApi.fill() {
        val math = workspace("Matemática")
        val law = workspace("Direito")
        val a = collections.create("Concurso A").data().collections.single().uid
        val b = collections.create("Concurso B").data().collections.first { it.name == "Concurso B" }.uid
        collections.setMembership(math, setOf(a, b)).data()
        collections.setMembership(law, setOf(a)).data()
    }

    private fun copies(dir: File): List<String> =
        File(dir, COLLECTIONS_BACKUPS).listFiles().orEmpty().map { it.name }.sorted()

    private fun untouched(dir: File) {
        assertFalse(File(dir, COLLECTIONS_IMPORT).exists())
        assertEquals(emptyList(), dir.list().orEmpty().filter { it.endsWith(".part") })
    }

    @Test
    fun theFileIsNamedByDayAndHoldsTheManifestAndOneDatabase() = runBlocking {
        val (dir, core) = folder("export")
        core.fill()

        assertEquals("mind-colecoes-2026-03-10.zip", core.collections.backupFileName().data())
        val file = File(root, "out.zip").also { it.writeBytes(core.exported()) }

        val members = unzip(file)
        assertEquals(setOf("manifest.json", "collections.db"), members.keys)
        assertContains(members.getValue("manifest.json").decodeToString(), "\"format\": \"mind-collections\"")
        untouched(dir)
        core.close()
    }

    @Test
    fun exportingWithNoCollectionsSaysThereIsNothing() = runBlocking {
        val (_, core) = folder("empty")

        val refused = assertIs<Result.Fail>(core.collections.exportBackup(CollectionsWritten()))

        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        core.close()
    }

    @Test
    fun aBackupBringsBackTheCollectionsAndTheirWorkspaces() = runBlocking {
        val (_, core) = folder("restore")
        core.fill()
        val before = core.collections.load().data()
        val backup = core.exported()
        core.collections.create("Outra").data()
        core.collections.delete(before.collections.first().uid).data()

        val found = core.collections.prepareImport(sourceOf(backup)).data()
        assertEquals(CollectionsCounts(2, 3, 0), found.incoming)
        assertEquals(CollectionsCounts(2, 1, 0), found.current)
        assertEquals("2026-03-10", found.exportedDay)
        val imported = core.collections.confirmImport().data()

        assertEquals(before, imported.view)
        assertNotNull(imported.keptAt)
        core.collections.create("Depois").data()
        assertEquals(listOf("Concurso A", "Concurso B", "Depois"), core.names())
        core.close()
    }

    @Test
    fun aBackupOfAnotherFolderKeepsItsLinksToWorkspacesThatAreNotHere() = runBlocking {
        val (_, other) = folder("other")
        other.fill()
        val backup = other.exported()
        other.close()
        val (_, core) = folder("mine")
        core.workspace("Só aqui")

        val found = core.collections.prepareImport(sourceOf(backup)).data()
        assertEquals(CollectionsCounts(2, 3, 3), found.incoming)
        assertEquals(null, found.current)
        val view = core.collections.confirmImport().data().view

        assertEquals(listOf("Concurso A", "Concurso B"), view.collections.map { it.name })
        assertEquals(listOf(2, 1), view.collections.map { it.absent })
        assertEquals(listOf(emptyList(), emptyList()), view.collections.map { it.workspaceIds })
        core.close()
    }

    @Test
    fun replacingKeepsACopyThatCanBeImportedBack() = runBlocking {
        val (_, other) = folder("source")
        other.collections.create("Vinda").data()
        val backup = other.exported()
        other.close()
        val (dir, core) = folder("target")
        core.fill()
        val mine = core.collections.load().data()

        core.collections.prepareImport(sourceOf(backup)).data()
        val imported = core.collections.confirmImport().data()

        assertEquals(listOf("Vinda"), imported.view.collections.map { it.name })
        val kept = File(assertNotNull(imported.keptAt))
        assertEquals(listOf(kept.name), copies(dir))
        assertTrue(kept.name.endsWith("-before-import.zip"), kept.name)
        now += DAY_MS
        core.collections.prepareImport(sourceOf(kept.readBytes())).data()
        assertEquals(mine, core.collections.confirmImport().data().view)
        core.close()
    }

    @Test
    fun givingUpChangesNothing() = runBlocking {
        val (dir, core) = folder("given-up")
        core.fill()
        val backup = core.exported()
        core.collections.create("Depois").data()
        core.collections.prepareImport(sourceOf(backup)).data()

        core.collections.cancelImport().data()

        assertIs<Result.Fail>(core.collections.confirmImport())
        assertEquals(listOf("Concurso A", "Concurso B", "Depois"), core.names())
        assertEquals(emptyList(), copies(dir))
        untouched(dir)
        core.close()
    }

    @Test
    fun onlyTheFiveLatestCopiesOfImportsStay() = runBlocking {
        val (dir, core) = folder("many")
        core.collections.create("Concurso A").data()
        val backup = core.exported()
        val others = listOf("collections-2000-before-0001_next.zip", "collections-2000-unreadable.db")
        File(dir, COLLECTIONS_BACKUPS).mkdirs()
        others.forEach { File(dir, "$COLLECTIONS_BACKUPS/$it").writeText("stays") }

        val kept = (1..7).map {
            now += DAY_MS
            core.collections.prepareImport(sourceOf(backup)).data()
            File(assertNotNull(core.collections.confirmImport().data().keptAt)).name
        }

        assertEquals((kept.takeLast(KEPT) + others).sorted(), copies(dir))
        core.close()
    }

    /** The manifest and the database of a good backup. */
    private suspend fun goodBackup(): Map<String, ByteArray> {
        val (_, core) = folder("good")
        core.collections.create("Química").data()
        val file = File(root, "good.zip").also { it.writeBytes(core.exported()) }
        core.close()
        return unzip(file)
    }

    private fun databaseWith(sql: String): ByteArray {
        val file = File(root, "made.db").also { it.delete() }
        BundledSQLiteDriver().open(file.absolutePath).use { connection: SQLiteConnection -> connection.execSQL(sql) }
        return file.readBytes()
    }

    @Test
    fun aFileThatDoesNotServeIsRefusedWithTheReasonAndNothingChanges() = runBlocking {
        val good = goodBackup()
        val manifest = good.getValue("manifest.json").decodeToString()
        val database = good.getValue("collections.db")
        fun with(manifestText: String = manifest, db: ByteArray? = database, extra: String? = null) = zipOf(
            buildMap {
                put("manifest.json", manifestText.encodeToByteArray())
                db?.let { put("collections.db", it) }
                extra?.let { put(it, byteArrayOf(1)) }
            },
        )
        val revision = GeneratedMigrations.collections.last().id
        val refusals = listOf(
            "not a zip".encodeToByteArray() to "não é um .zip",
            zipOf(mapOf("collections.db" to database)) to "não é um backup das coleções",
            with(manifest.replace("mind-collections", "mind-workspace")) to "backup de um workspace",
            with(manifest.replace("mind-collections", "mind-planning")) to "backup do planejamento",
            with(manifest.replace("\"format_version\": 1", "\"format_version\": 2")) to "versão mais nova",
            with(manifest.replace(revision, "9999_future.sql")) to "versão mais nova",
            with(extra = "../outside") to "arquivo que não é dele",
            with(db = null) to "não contém as coleções",
            with(db = "garbage".repeat(200).encodeToByteArray()) to "danificadas",
            with(db = database.copyOf(database.size / 2)) to "danificadas",
            with(db = databaseWith("CREATE TABLE other (id integer)")) to "danificadas",
        )
        val (dir, core) = folder("refusing")
        core.collections.create("Concurso A").data()

        for ((bytes, reason) in refusals) {
            val refused = assertIs<Result.Fail>(core.collections.prepareImport(sourceOf(bytes)), reason)
            assertContains(refused.error.message, reason)
            assertIs<Result.Fail>(core.collections.confirmImport())
            untouched(dir)
        }

        assertEquals(listOf("Concurso A"), core.names())
        assertEquals(emptyList(), copies(dir))
        assertFalse(File(root, "outside").exists())
        core.close()
    }

    @Test
    fun collectionsThatCannotBeReadAreKeptAsTheyAreAndReplaced() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, first) = folder("broken")
        first.collections.create("Concurso A").data()
        first.close()
        val garbage = "not a database ".repeat(300).encodeToByteArray()
        File(dir, "collections.db").writeBytes(garbage)
        val core = core(dir)
        assertIs<Result.Fail>(core.collections.load())

        val found = core.collections.prepareImport(sourceOf(backup)).data()
        assertTrue(found.unreadable)
        val imported = core.collections.confirmImport().data()

        assertEquals(listOf("Química"), imported.view.collections.map { it.name })
        assertContentEquals(garbage, File(assertNotNull(imported.keptAt)).readBytes())
        core.close()
    }

    @Test
    fun nothingIsReplacedWhenTheCopyCannotBeMade() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, core) = folder("no-room")
        core.collections.create("Concurso A").data()
        File(dir, COLLECTIONS_BACKUPS).writeText("in the way")
        core.collections.prepareImport(sourceOf(backup)).data()

        assertIs<Result.Fail>(core.collections.confirmImport())

        assertEquals(listOf("Concurso A"), core.names())
        core.close()
    }

    /** A core whose swap of the collections fails right before the new database takes its place. */
    private fun interrupted(dir: File): CoreApi {
        val real = BundledStoreFactory(nowMs = { now })
        val failing = object : StoreFactory by real {
            override fun collectionsCopies(dataDir: String) = JvmCollectionCopies(dataDir) { error("power cut") }
        }
        return DefaultCoreApi(failing, dir.absolutePath, MindCore.known, { 0 }, nowMs = { now })
    }

    @Test
    fun anInterruptedSwapLeavesTheWholeCollectionsThatWereThere() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, first) = folder("cut")
        first.collections.create("Concurso A").data()
        first.close()
        val core = interrupted(dir)
        core.collections.create("Concurso B").data()
        core.collections.prepareImport(sourceOf(backup)).data()

        assertIs<Result.Fail>(core.collections.confirmImport())
        core.close()

        val again = core(dir)
        assertEquals(listOf("Concurso A", "Concurso B"), again.names())
        again.collections.create("Concurso C").data()
        again.close()
    }

    @Test
    fun aFolderOnlyBeingReadImportsNothing() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, first) = folder("reading")
        first.collections.create("Concurso A").data()
        first.close()
        assertTrue(File(dir, ".mind-kmp-data").delete())
        val core = core(dir)

        val refused = assertIs<Result.Fail>(core.collections.prepareImport(sourceOf(backup)))

        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        assertEquals(listOf("Concurso A"), core.names())
        untouched(dir)
        core.close()
    }

    private fun query(dir: File, sql: String): List<String?> =
        readOnlyDriver(File(dir, "collections.db").absolutePath).use { driver ->
            driver.rows(sql) { Columns(it).text() }
        }

    @Test
    fun aRestoredBackupIsALogOfItsOwnAndForgetsWhatWasRememberedAboutPeers() = runBlocking {
        val (sourceDir, source) = folder("source")
        source.fill()
        writableDriver(File(sourceDir, "collections.db").absolutePath).use { driver ->
            driver.run(
                "INSERT INTO sync_log (id, log_id, owner, born_log, born_seq) VALUES (1, 'old', 'someone', NULL, NULL)",
                emptyList(),
            )
            driver.run("INSERT INTO sync_peer (log_id, received, seen) VALUES ('peer', 5, 5)", emptyList())
        }
        val backup = source.exported()
        val sourceWriter = query(sourceDir, "SELECT device FROM writer").single()
        source.close()
        val (dir, core) = folder("target")

        core.collections.prepareImport(sourceOf(backup)).data()
        core.collections.confirmImport().data()
        core.close()

        assertEquals(emptyList(), query(dir, "SELECT log_id FROM sync_log"))
        assertEquals(emptyList(), query(dir, "SELECT log_id FROM sync_peer"))
        assertTrue(query(dir, "SELECT device FROM writer").single() != sourceWriter)
    }
}
