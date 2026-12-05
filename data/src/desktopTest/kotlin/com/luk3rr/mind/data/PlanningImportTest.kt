/*
 * Filename: PlanningImportTest.kt
 * Created on: December 5, 2026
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
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceCreateInput
import com.luk3rr.mind.core.planning.LaneState
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.PlanningCounts
import com.luk3rr.mind.core.planning.TaskDraft
import com.luk3rr.mind.core.store.StoreFactory
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val START = 1_773_154_800_000L
private const val DAY_MS = 86_400_000L

/** How many copies of imports the owner chose to keep. */
private const val KEPT = 5

private fun <T> Result<T>.data(): T = assertIs<Result.Ok<T>>(this).data

private fun sourceOf(bytes: ByteArray) = object : ByteSource {
    private val input = ByteArrayInputStream(bytes)

    override suspend fun read(buffer: ByteArray): Int = input.read(buffer)

    override fun close() = Unit
}

private class Written : ByteSink {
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

/** Importing a backup of the planning over real files, in folders of its own that are removed after each test. */
@Suppress("TooManyFunctions") // one test per behaviour, and what they share
class PlanningImportTest {
    private val root = Files.createTempDirectory("mind-planning-import").toFile()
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

    private suspend fun CoreApi.exported(): ByteArray = Written().also { planning.exportBackup(it).data() }.out
        .toByteArray()

    private suspend fun CoreApi.plan(): PlanView = planning.load().data()

    private suspend fun CoreApi.titles() = plan().queue.map { it.title }

    /** A planning with a bit of everything a backup has to carry. */
    private suspend fun CoreApi.fill() {
        val plan = planning.createSubject("Álgebra").data()
        val algebra = plan.queue.single()
        planning.createSubject("Biologia").data()
        planning.createSubject("História").data()
        planning.addLane(algebra.uid, "Revisando", LaneState.DOING).data()
        val marked = planning.addMarker("Resumo").data().markers.map { it.uid }.toSet()
        val lane = algebra.lanes.first().uid
        val parent = planning.createTask(
            TaskDraft(algebra.uid, lane, "Funções", marked, "Linha 1\nLinha 2", listOf("base"), "2026-03-20"),
        ).data().subject(algebra.uid)!!.tasks.single()
        planning.createTask(TaskDraft(algebra.uid, lane, "Composta", parentUid = parent.uid)).data()
        planning.advance().data()
        planning.completeSubject(plan().queue.last().uid).data()
    }

    private fun copies(dir: File): List<String> = File(dir, PLANNING_BACKUPS).list().orEmpty().sorted()

    private fun untouched(dir: File) {
        assertFalse(File(dir, PLANNING_IMPORT).exists(), "the examined file stayed behind")
    }

    @Test
    fun aPlanningExportedInOneFolderLooksTheSameInAnother() = runBlocking {
        val (here, first) = folder("here")
        first.fill()
        val original = first.plan()
        val backup = first.exported()
        first.close()
        val (there, second) = folder("there")

        val found = second.planning.prepareImport(sourceOf(backup)).data()
        assertEquals(PlanningCounts(2, 1, 2), found.incoming)
        assertNull(found.current)
        assertFalse(found.replaces)
        assertEquals("2026-03-10", found.exportedDay)
        val imported = second.planning.confirmImport().data()

        assertNull(imported.keptAt)
        assertEquals(original, imported.plan)
        second.close()
        val writer = "SELECT device FROM writer"
        assertNotEquals(planningDb(here) { it.texts(writer) }, planningDb(there) { it.texts(writer) })
        val changes = "SELECT entity, uid, stamp, device FROM change ORDER BY seq"
        assertEquals(planningDb(here) { it.texts(changes) }, planningDb(there) { it.texts(changes) })
        untouched(there)
    }

    @Test
    fun whatIsImportedCanBeChangedUnderTheDeviceThatImportedIt() = runBlocking {
        val (_, first) = folder("origin")
        first.fill()
        val backup = first.exported()
        first.close()
        val (there, second) = folder("target")
        second.planning.prepareImport(sourceOf(backup)).data()
        second.planning.confirmImport().data()

        second.planning.createSubject("Química").data()
        second.close()

        val device = planningDb(there) { it.texts("SELECT device FROM writer") }.single()
        val last = planningDb(there) { it.texts("SELECT device FROM change ORDER BY seq DESC LIMIT 1") }.single()
        assertEquals(device, last)
    }

    @Test
    fun theLinkToAWorkspaceComesBackWithTheWorkspace() = runBlocking {
        val (_, first) = folder("linked")
        val workspace = first.workspaces.create(WorkspaceCreateInput("Biologia")).data()
        val subject = first.planning.createSubject("Biologia").data().queue.single()
        first.planning.linkWorkspace(subject.uid, workspace.id).data()
        val planning = first.exported()
        val study = Written().also { first.backup.export(workspace.id, it).data() }.out.toByteArray()
        first.close()
        val (_, second) = folder("linked-there")
        second.planning.prepareImport(sourceOf(planning)).data()
        assertNull(second.planning.confirmImport().data().plan.queue.single().workspace)

        second.backup.import(sourceOf(study)).data()

        assertEquals("Biologia", second.plan().queue.single().workspace?.name)
        second.close()
    }

    @Test
    fun replacingKeepsACopyThatCanBeImportedBack() = runBlocking {
        val (_, other) = folder("other")
        other.planning.createSubject("Química").data()
        val backup = other.exported()
        other.close()
        val (dir, core) = folder("mine")
        core.fill()
        val mine = core.plan()

        val found = core.planning.prepareImport(sourceOf(backup)).data()
        assertEquals(PlanningCounts(2, 1, 2), found.current)
        assertEquals(PlanningCounts(1, 0, 0), found.incoming)
        val imported = core.planning.confirmImport().data()

        assertEquals(listOf("Química"), imported.plan.queue.map { it.title })
        val kept = File(assertNotNull(imported.keptAt))
        assertEquals(listOf(kept.name), copies(dir))
        assertTrue(kept.name.endsWith("-before-import.zip"), kept.name)
        now += DAY_MS
        core.planning.prepareImport(sourceOf(kept.readBytes())).data()
        val back = core.planning.confirmImport().data().plan
        assertEquals(mine.queue.map { it.title }, back.queue.map { it.title })
        assertEquals(mine.concluded.map { it.title }, back.concluded.map { it.title })
        assertEquals(
            mine.subjects.flatMap {
                it.tasks
            }.map { it.uid },
            back.subjects.flatMap { it.tasks }.map { it.uid },
        )
        core.close()
    }

    @Test
    fun givingUpChangesNothing() = runBlocking {
        val (dir, core) = folder("given-up")
        core.planning.createSubject("Álgebra").data()
        val backup = core.exported()
        core.planning.createSubject("Biologia").data()
        core.planning.prepareImport(sourceOf(backup)).data()

        core.planning.cancelImport().data()

        assertIs<Result.Fail>(core.planning.confirmImport())
        assertEquals(listOf("Álgebra", "Biologia"), core.titles())
        assertEquals(emptyList(), copies(dir))
        untouched(dir)
        core.close()
    }

    @Test
    fun onlyTheFiveLatestCopiesOfImportsStay() = runBlocking {
        val (dir, core) = folder("many")
        core.planning.createSubject("Álgebra").data()
        val backup = core.exported()
        val others = listOf("planning-2000-before-0001_task_description.zip", "planning-2000-unreadable.db")
        File(dir, PLANNING_BACKUPS).mkdirs()
        others.forEach { File(dir, "$PLANNING_BACKUPS/$it").writeText("stays") }

        val kept = (1..7).map {
            now += DAY_MS
            core.planning.prepareImport(sourceOf(backup)).data()
            File(assertNotNull(core.planning.confirmImport().data().keptAt)).name
        }

        assertEquals((kept.takeLast(KEPT) + others).sorted(), copies(dir))
        core.close()
    }

    /** The manifest and the database of a good backup. */
    private suspend fun goodBackup(): Map<String, ByteArray> {
        val (_, core) = folder("good")
        core.planning.createSubject("Química").data()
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
        val database = good.getValue("planning.db")
        fun with(manifestText: String = manifest, db: ByteArray? = database, extra: String? = null) = zipOf(
            buildMap {
                put("manifest.json", manifestText.encodeToByteArray())
                db?.let { put("planning.db", it) }
                extra?.let { put(it, byteArrayOf(1)) }
            },
        )
        val revision = GeneratedMigrations.planning.last().id
        val refusals = listOf(
            "not a zip".encodeToByteArray() to "não é um .zip",
            zipOf(mapOf("planning.db" to database)) to "não é um backup do planejamento",
            with(manifest.replace("mind-planning", "mind-workspace")) to "backup de um workspace",
            with(manifest.replace("\"format_version\": 1", "\"format_version\": 2")) to "versão mais nova",
            with(manifest.replace(revision, "9999_future.sql")) to "versão mais nova",
            with(extra = "../outside") to "arquivo que não é dele",
            with(db = null) to "não contém o planejamento",
            with(db = "garbage".repeat(200).encodeToByteArray()) to "danificado",
            with(db = database.copyOf(database.size / 2)) to "danificado",
            with(db = databaseWith("CREATE TABLE other (id integer)")) to "danificado",
        )
        val (dir, core) = folder("refusing")
        core.planning.createSubject("Álgebra").data()

        for ((bytes, reason) in refusals) {
            val refused = assertIs<Result.Fail>(core.planning.prepareImport(sourceOf(bytes)), reason)
            assertContains(refused.error.message, reason)
            assertIs<Result.Fail>(core.planning.confirmImport())
            untouched(dir)
        }

        assertEquals(listOf("Álgebra"), core.titles())
        assertEquals(emptyList(), copies(dir))
        assertFalse(File(root, "outside").exists())
        core.close()
    }

    @Test
    fun aBackupOfAnOlderFormatIsConvertedAndTheFileIsLeftAlone() = runBlocking {
        val (older, first) = folder("older")
        first.close()
        BundledSQLiteDriver().open(File(older, "planning.db").absolutePath).use { connection ->
            val driver = BundledSqlDriver(connection)
            MigrationRunner(driver) { "2026-03-10T15:00:00.000Z" }.apply(GeneratedMigrations.planning.take(1))
            driver.run(
                "INSERT INTO subject (uid, title, rank, created_at) VALUES ('s', 'Álgebra', 'h', 'x')",
            )
            driver.run(
                "INSERT INTO lane (uid, subject_uid, title, state, rank, created_at) " +
                    "VALUES ('l', 's', 'A fazer', 'todo', 'h', 'x')",
            )
            driver.run(
                "INSERT INTO task (uid, subject_uid, lane_uid, title, stopped_at_note, rank, created_at) " +
                    "VALUES ('t', 's', 'l', 'Funções', 'Composta', 'h', 'x')",
            )
        }
        // The copy taken before converting is a backup in the older format.
        val converting = core(older)
        converting.plan()
        converting.close()
        val file = File(older, PLANNING_BACKUPS).listFiles().orEmpty().single()
        val bytes = file.readBytes()
        val (_, second) = folder("newer")

        second.planning.prepareImport(sourceOf(bytes)).data()
        val plan = second.planning.confirmImport().data().plan

        assertEquals("Composta", plan.queue.single().tasks.single().description)
        assertContentEquals(bytes, file.readBytes())
        second.close()
    }

    @Test
    fun aPlanningThatCannotBeReadIsKeptAsItIsAndReplaced() = runBlocking {
        val backup = goodBackup().let { zipOf(it) }
        val (dir, first) = folder("broken")
        first.close()
        val garbage = "not a database ".repeat(300).encodeToByteArray()
        File(dir, "planning.db").writeBytes(garbage)
        val core = core(dir)
        assertIs<Result.Fail>(core.planning.load())

        val found = core.planning.prepareImport(sourceOf(backup)).data()
        assertTrue(found.unreadable)
        val imported = core.planning.confirmImport().data()

        assertEquals(listOf("Química"), imported.plan.queue.map { it.title })
        assertContentEquals(garbage, File(assertNotNull(imported.keptAt)).readBytes())
        core.close()
    }

    @Test
    fun nothingIsReplacedWhenTheCopyCannotBeMade() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, core) = folder("no-room")
        core.planning.createSubject("Álgebra").data()
        File(dir, PLANNING_BACKUPS).writeText("in the way")
        core.planning.prepareImport(sourceOf(backup)).data()

        assertIs<Result.Fail>(core.planning.confirmImport())

        assertEquals(listOf("Álgebra"), core.titles())
        core.close()
    }

    /** A core whose swap of the planning fails right before the new database takes its place. */
    private fun interrupted(dir: File): CoreApi {
        val real = BundledStoreFactory(nowMs = { now })
        val failing = object : StoreFactory by real {
            override fun planningCopies(dataDir: String) = JvmPlanningCopies(dataDir) { error("power cut") }
        }
        return DefaultCoreApi(failing, dir.absolutePath, MindCore.known, { 0 }, nowMs = { now })
    }

    @Test
    fun anInterruptedSwapLeavesTheWholePlanningThatWasThere() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, first) = folder("cut")
        first.planning.createSubject("Álgebra").data()
        first.close()
        val core = interrupted(dir)
        core.plan()
        core.planning.createSubject("Biologia").data()
        core.planning.prepareImport(sourceOf(backup)).data()

        assertIs<Result.Fail>(core.planning.confirmImport())
        core.close()

        val again = core(dir)
        assertEquals(listOf("Álgebra", "Biologia"), again.titles())
        again.planning.createSubject("História").data()
        again.close()
    }

    @Test
    fun aFolderOnlyBeingReadImportsNothing() = runBlocking {
        val backup = zipOf(goodBackup())
        val (dir, first) = folder("reading")
        first.planning.createSubject("Álgebra").data()
        first.close()
        assertTrue(File(dir, ".mind-kmp-data").delete())
        val core = core(dir)

        val refused = assertIs<Result.Fail>(core.planning.prepareImport(sourceOf(backup)))

        assertEquals(ErrorCode.VALIDATION_ERROR, refused.error.code)
        assertEquals(listOf("Álgebra"), core.titles())
        untouched(dir)
        core.close()
    }
}
