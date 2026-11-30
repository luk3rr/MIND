/*
 * Filename: SnapshotStoreTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.data

import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.store.FOLDER_MARKER_FILE
import com.luk3rr.mind.core.store.KnownMigrations
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.Incoming
import com.luk3rr.mind.core.sync.ManifestFile
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SnapshotStore
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.VersionVector
import com.luk3rr.mind.data.workspace.WorkspaceDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val FOLDER = "study"
private const val SYNC_ID = "11111111-2222-4333-8444-555555555555"

private val KNOWN =
    KnownMigrations(
        app = GeneratedMigrations.app.map { it.id },
        workspace = GeneratedMigrations.workspace.map { it.id },
    )

private fun counter(prefix: String): IdSource {
    var n = 0
    return IdSource { "$prefix-${++n}" }
}

private fun claimed(): File = copyFixtureDataDir("practice", FOLDER).also {
    File(it, FOLDER_MARKER_FILE).writeText("mind-kmp-data v1\n")
}

private fun dbOf(dir: File) = File(dir, "workspaces/$FOLDER/workspace.db")

private fun storeOf(dir: File, onStep: (ApplyStep) -> Unit = {}) =
    FileSnapshotStore(dir.absolutePath, KNOWN, { NOW }, counter("id-${System.nanoTime()}"), onStep)

private fun coreOf(dir: File, device: String) =
    DefaultCoreApi(BundledStoreFactory { device }, dir.absolutePath, KNOWN) { NOW }

private fun vectorOf(dir: File): VersionVector {
    val driver = readOnlyDriver(dbOf(dir).path)
    try {
        return WorkspaceDatabase(driver).syncVector()
    } finally {
        driver.close()
    }
}

private fun bytesOf(block: (ByteSink) -> Unit): ByteArray {
    val out = ByteArrayOutputStream()
    block(
        object : ByteSink {
            override fun write(bytes: ByteArray, offset: Int, length: Int) = out.write(bytes, offset, length)
        },
    )
    return out.toByteArray()
}

private object NullSink : ByteSink {
    override fun write(bytes: ByteArray, offset: Int, length: Int) = Unit
}

private fun Incoming.fill(bytes: ByteArray): Incoming = also { write(bytes, 0, bytes.size) }

private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
    "%02x".format(it)
}

private suspend fun renameFirstTopic(core: com.luk3rr.mind.core.CoreApi, name: String) {
    check(core.openWorkspace(1) is Result.Ok)
    val topic = (core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics.first()
    check(core.topics.rename(TopicRenameInput(1, topic.id, name)) is Result.Ok)
}

private fun firstTopicIn(database: File): String {
    val driver = readOnlyDriver(database.path)
    try {
        return driver.executeQuery(
            null,
            "SELECT name FROM topic ORDER BY name LIMIT 1",
            { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult.Value(checkNotNull(cursor.getString(0)))
            },
            0,
        ).value
    } finally {
        driver.close()
    }
}

/** Keeps the data folder a snapshot was applied to where `scripts/parity/reopen.ts` opens it with the Electron core. */
private suspend fun keepForTheElectronCore(name: String, dir: File) {
    val core = coreOf(dir, "reader")
    check(core.openWorkspace(1) is Result.Ok)
    val topics = (core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics
    core.close()
    val target = File(checkNotNull(System.getProperty("mind.reopenDir")) { "mind.reopenDir is not set" }, name)
    target.deleteRecursively()
    dir.copyRecursively(target)
    File(target, "workspaces/$FOLDER").listFiles { file -> file.name.endsWith("-wal") || file.name.endsWith("-shm") }
        ?.forEach { it.delete() }
    val rows = topics.joinToString(",") {
        """{"id":${it.id},"name":${Json.encodeToString(String.serializer(), it.name)}}"""
    }
    File(target, "expected.json").writeText(
        """{"workspaceFolder":"$FOLDER","cardState":[],"reviewLog":[],"topics":[$rows]}""",
    )
}

private suspend fun firstTopicName(dir: File): String {
    val core = coreOf(dir, "reader")
    check(core.openWorkspace(1) is Result.Ok)
    val name = (core.topics.list(WorkspaceOnlyInput(1)) as Result.Ok).data.topics.first().name
    core.close()
    return name
}

/** A source and a destination copy of the same workspace, both linked to the same sync id. */
private class Pair2 {
    val source = claimed()
    val target = claimed()

    suspend fun linked(): Pair2 {
        storeOf(source).enable(FOLDER, SYNC_ID, "dev-a")
        storeOf(target).enable(FOLDER, SYNC_ID, "dev-b")
        return this
    }
}

@Suppress("TooManyFunctions")
class SnapshotStoreTest {
    @Test
    fun theVectorCountsEveryWriteOfTheDeviceAndNothingBeforeSyncIsOn() = runBlocking {
        val dir = claimed()
        val core = coreOf(dir, "dev-a")
        renameFirstTopic(core, "Before sync")
        assertEquals(VersionVector(), vectorOf(dir))
        assertEquals(null, storeOf(dir).stateOf(FOLDER).syncId)

        storeOf(dir).enable(FOLDER, SYNC_ID, "dev-a")
        assertEquals(1L, vectorOf(dir)["dev-a"])
        renameFirstTopic(core, "One")
        renameFirstTopic(core, "Two")
        core.close()
        assertEquals(3L, vectorOf(dir)["dev-a"])
        assertEquals(SYNC_ID, storeOf(dir).stateOf(FOLDER).syncId)
    }

    @Test
    fun aWriteThatFailsDoesNotCountInTheVector() = runBlocking {
        val dir = claimed()
        storeOf(dir).enable(FOLDER, SYNC_ID, "dev-a")
        val store = BundledStoreFactory { "dev-a" }.openWritableWorkspace(dir.absolutePath, FOLDER)
        assertFailsWith<IllegalStateException> { store.write { error("boom") } }
        store.close()
        assertEquals(1L, vectorOf(dir)["dev-a"])
    }

    @Test
    fun aSnapshotHoldsOnlyTheWorkspaceAndTheLatestWrite() = runBlocking {
        val dir = claimed()
        val core = coreOf(dir, "dev-a")
        storeOf(dir).enable(FOLDER, SYNC_ID, "dev-a")
        renameFirstTopic(core, "Latest")
        val store = storeOf(dir)
        val manifest = store.create(FOLDER, "Study")
        val bytes = bytesOf { sink -> runBlocking { store.readSnapshot(manifest.snapshotId, sink) } }
        assertEquals(manifest.dbSize, bytes.size.toLong())
        assertEquals(manifest.dbSha256, sha(bytes))
        assertEquals(2L, manifest.vector["dev-a"])
        val copy = File.createTempFile("mind-snapshot-", ".db").also { it.writeBytes(bytes) }
        val driver = readOnlyDriver(copy.path)
        val tables = driver.executeQuery(
            null,
            "SELECT name FROM sqlite_master WHERE type = 'table'",
            { cursor ->
                val names = mutableListOf<String>()
                while (cursor.next().value) names += checkNotNull(cursor.getString(0))
                app.cash.sqldelight.db.QueryResult.Value(names)
            },
            0,
        ).value
        driver.close()
        core.close()
        assertTrue("item" in tables)
        for (private in listOf("consent", "setting", "cost_ledger", "model_price")) assertFalse(private in tables)
    }

    @Test
    fun aSnapshotOfAWorkspaceWithSyncOffIsRefused() = runBlocking {
        val error = assertFailsWith<SyncException> { storeOf(claimed()).create(FOLDER, "Study") }
        assertEquals(SyncErrorCode.SYNC_OFF, error.code)
    }

    @Test
    fun aSnapshotThatIsUnknownOrOldIsGone() = runBlocking {
        val dir = claimed()
        storeOf(dir).enable(FOLDER, SYNC_ID, "dev-a")
        var now = NOW
        val store = FileSnapshotStore(dir.absolutePath, KNOWN, { now }, counter("s"))
        val manifest = store.create(FOLDER, "Study")
        now += 5 * 60_000L
        val error = assertFailsWith<SyncException> { store.readSnapshot(manifest.snapshotId) { _, _, _ -> } }
        assertEquals(SyncErrorCode.SNAPSHOT_GONE, error.code)
    }

    private suspend fun SnapshotStore.readSnapshot(id: String, sink: (ByteArray, Int, Int) -> Unit) = readSnapshot(
        id,
        object : ByteSink {
            override fun write(bytes: ByteArray, offset: Int, length: Int) = sink(bytes, offset, length)
        },
    )

    private suspend fun transfer(from: File, to: File): Pair<SnapshotManifest, Incoming> {
        val source = storeOf(from)
        val manifest = source.create(FOLDER, "Study")
        val bytes = bytesOf { sink -> runBlocking { source.readSnapshot(manifest.snapshotId, sink) } }
        return manifest to storeOf(to).openIncoming(FOLDER).fill(bytes)
    }

    @Test
    fun onlyTheNewestSafetyCopiesAreKept() = runBlocking {
        val pair = Pair2().linked()
        val core = coreOf(pair.source, "dev-a")
        var last = ""
        repeat(KEEP_BACKUPS + 3) { round ->
            renameFirstTopic(core, "Round $round")
            val (manifest, incoming) = transfer(pair.source, pair.target)
            last = storeOf(pair.target).apply(FOLDER, manifest, incoming).backupPath
        }
        core.close()
        val backups = File(pair.target, "workspaces/$FOLDER/sync-backups").list().orEmpty()
        assertEquals(KEEP_BACKUPS, backups.size)
        assertTrue(File(last).isFile)
    }

    @Test
    fun theSummaryCountsWhatTheWorkspaceHolds() = runBlocking {
        val dir = claimed()
        val summary = storeOf(dir).stateOf(FOLDER).summary
        val driver = readOnlyDriver(dbOf(dir).path)
        val expected = driver.summary()
        driver.close()
        assertEquals(expected, summary)
        assertTrue(expected.cards + expected.questions > 0)
    }

    @Test
    fun aNewerSnapshotReplacesTheDatabaseAndKeepsASafetyCopy() = runBlocking {
        val pair = Pair2().linked()
        val core = coreOf(pair.source, "dev-a")
        renameFirstTopic(core, "A renamed on the source")
        core.close()
        val before = firstTopicName(pair.target)
        val (manifest, incoming) = transfer(pair.source, pair.target)
        val applied = storeOf(pair.target).apply(FOLDER, manifest, incoming)
        assertFalse(File(pair.target, "workspaces/$FOLDER/workspace.db-wal").exists())
        assertEquals("A renamed on the source", firstTopicName(pair.target))
        assertEquals(manifest.vector.normalized(), vectorOf(pair.target))
        assertTrue(File(applied.backupPath).isFile)
        assertEquals(before, firstTopicIn(File(applied.backupPath)))
        keepForTheElectronCore("synced-snapshot", pair.target)
    }

    @Test
    fun anyFailureLeavesTheDatabaseExactlyAsItWas() = runBlocking {
        for (step in ApplyStep.entries) {
            val pair = Pair2().linked()
            val before = sha(dbOf(pair.target).readBytes())
            val (manifest, incoming) = transfer(pair.source, pair.target)
            val store = storeOf(pair.target) { if (it == step) error("stop at $it") }
            assertFailsWith<IllegalStateException>(step.name) {
                runBlocking { store.apply(FOLDER, manifest, incoming) }
            }
            assertEquals(before, sha(dbOf(pair.target).readBytes()), step.name)
        }
    }

    @Test
    fun aDamagedOrMismatchedSnapshotIsRefused() = runBlocking {
        val pair = Pair2().linked()
        val before = sha(dbOf(pair.target).readBytes())
        val (manifest, incoming) = transfer(pair.source, pair.target)
        val bad = storeOf(pair.target).openIncoming(FOLDER).fill(
            File(
                incoming.let {
                    (it as FileIncoming).file.path
                },
            ).readBytes().also {
                it[100] =
                    (it[100] + 1).toByte()
            },
        )
        val error = assertFailsWith<SyncException> { storeOf(pair.target).apply(FOLDER, manifest, bad) }
        assertEquals(SyncErrorCode.HASH_MISMATCH, error.code)
        assertEquals(before, sha(dbOf(pair.target).readBytes()))
    }

    @Test
    fun aFolderThatWasNotClaimedIsNotWritten() = runBlocking {
        val pair = Pair2().linked()
        val (manifest, incoming) = transfer(pair.source, pair.target)
        File(pair.target, FOLDER_MARKER_FILE).delete()
        val error = assertFailsWith<SyncException> { storeOf(pair.target).apply(FOLDER, manifest, incoming) }
        assertEquals(SyncErrorCode.FOLDER_NOT_CLAIMED, error.code)
    }

    @Test
    fun aSnapshotFromANewerSchemaIsRefused() = runBlocking {
        val pair = Pair2().linked()
        val driver = writableDriver(dbOf(pair.source).path)
        driver.execute(null, "INSERT INTO _migrations (id, applied_at) VALUES ('9999_future', 'x')", 0)
        driver.close()
        val (manifest, incoming) = transfer(pair.source, pair.target)
        val error = assertFailsWith<SyncException> { storeOf(pair.target).apply(FOLDER, manifest, incoming) }
        assertEquals(SyncErrorCode.SCHEMA_NEWER, error.code)
    }

    @Test
    fun anotherWorkspaceIsNotAcceptedUnderThisIdentity() = runBlocking {
        val pair = Pair2().linked()
        val (manifest, incoming) = transfer(pair.source, pair.target)
        val error = assertFailsWith<SyncException> {
            storeOf(pair.target).apply(FOLDER, manifest.copy(syncId = "another"), incoming)
        }
        assertEquals(SyncErrorCode.HASH_MISMATCH, error.code)
    }

    @Test
    fun aWorkspaceBeingWrittenByAnotherProcessIsNotReplaced() = runBlocking {
        val pair = Pair2().linked()
        val (manifest, incoming) = transfer(pair.source, pair.target)
        val busy = writableDriver(dbOf(pair.target).path)
        busy.execute(null, "BEGIN IMMEDIATE", 0)
        val error = try {
            assertFailsWith<SyncException> { storeOf(pair.target).apply(FOLDER, manifest, incoming) }
        } finally {
            busy.execute(null, "ROLLBACK", 0)
            busy.close()
        }
        assertEquals(SyncErrorCode.WRITER_ACTIVE, error.code)
    }

    @Test
    fun filesTravelByHashAndAreCheckedBeforeTheyAreKept() = runBlocking {
        val pair = Pair2().linked()
        val content = "image bytes".encodeToByteArray()
        val hash = sha(content)
        val images = File(pair.source, "workspaces/$FOLDER/files/images").also { it.mkdirs() }
        File(images, "$hash.png").writeBytes(content)
        val source = storeOf(pair.source)
        val manifest = source.create(FOLDER, "Study")
        assertEquals(listOf(ManifestFile(hash, "png", content.size.toLong())), manifest.files)

        val target = storeOf(pair.target)
        assertEquals(manifest.files, target.missingFiles(FOLDER, manifest))
        val received = bytesOf { sink -> runBlocking { source.readFile(FOLDER, hash, sink) } }
        assertEquals(content.toList(), received.toList())

        val wrong = target.openIncoming(FOLDER).fill("other".encodeToByteArray())
        assertEquals(
            SyncErrorCode.HASH_MISMATCH,
            assertFailsWith<SyncException> {
                target.storeFile(FOLDER, manifest.files[0], wrong)
            }.code,
        )
        assertEquals(manifest.files, target.missingFiles(FOLDER, manifest))

        target.storeFile(FOLDER, manifest.files[0], target.openIncoming(FOLDER).fill(content))
        assertEquals(emptyList(), target.missingFiles(FOLDER, manifest))
    }

    @Test
    fun aFileNameThatCouldLeaveTheFolderIsRefused() = runBlocking {
        val pair = Pair2().linked()
        val target = storeOf(pair.target)
        val evil = ManifestFile("../../escape", "png", 1)
        assertFailsWith<SyncException> {
            target.storeFile(FOLDER, evil, target.openIncoming(FOLDER).fill(byteArrayOf(1)))
        }
        assertFailsWith<SyncException> { target.readFile(FOLDER, "../../app", NullSink) }
        Unit
    }

    @Test
    fun theSha256VectorsHold() {
        val vectors = Json.parseToJsonElement(fixtureText("sync/vectors.json")).jsonObject
        for (case in vectors.getValue("sha256").jsonArray) {
            val fields = case.jsonObject
            assertEquals(
                fields.getValue("expected").jsonPrimitive.content,
                sha(fields.getValue("utf8").jsonPrimitive.content.encodeToByteArray()),
            )
        }
    }
}
