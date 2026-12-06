/*
 * Filename: JvmCollectionCopies.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.StagedArchive
import com.luk3rr.mind.core.collections.CollectionsCopies
import com.luk3rr.mind.core.store.CollectionsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipOutputStream

/** Where the copies of the collections the app takes on its own stay, inside the data folder. */
internal const val COLLECTIONS_BACKUPS = "collections-backups"

/** Where a backup is examined before it takes the place of the collections, inside the data folder. */
internal const val COLLECTIONS_IMPORT = "collections-import"

private const val DATABASE = "collections.db"
private val SIDE_FILES = listOf("-wal", "-shm")
private const val NEW_WRITER = "UPDATE writer SET device = lower(hex(randomblob(16)))"

/** What the database remembers about the exchange; a restored one is a log of its own and compares everything again. */
private val EXCHANGE_MEMORY = listOf("sync_log", "sync_peer", "sync_discarded")

/** The backups of the collections of a data folder, over the JVM. Tests interrupt the swap with [beforeSwap]. */
@Suppress("TooManyFunctions") // one function per file operation of the port
internal class JvmCollectionCopies(private val dataDir: String, private val beforeSwap: () -> Unit = {}) :
    CollectionsCopies {
    private val current = File(dataDir, DATABASE)
    private val aside = File(dataDir, COLLECTIONS_IMPORT)
    private val received = File(aside, DATABASE)

    override suspend fun write(manifestJson: String, sink: ByteSink) = withContext(Dispatchers.IO) {
        writeZip(manifestJson, SinkStream(sink))
    }

    override suspend fun keep(name: String, manifestJson: String): String = withContext(Dispatchers.IO) {
        val folder = File(dataDir, COLLECTIONS_BACKUPS)
        createDirectories(folder.absolutePath)
        val target = File(folder, "$name.zip")
        val draft = File(folder, "$name.zip.part")
        try {
            draft.outputStream().use { writeZip(manifestJson, it) }
            renameFile(draft.absolutePath, target.absolutePath)
        } finally {
            draft.delete()
        }
        target.absolutePath
    }

    override suspend fun isSound(): Boolean = withContext(Dispatchers.IO) { isSoundDatabase(current.absolutePath) }

    override suspend fun keepAsItIs(name: String): String = withContext(Dispatchers.IO) {
        val folder = File(dataDir, COLLECTIONS_BACKUPS)
        createDirectories(folder.absolutePath)
        val target = File(folder, "$name.db")
        // The log goes first: the copy only gets the name of a database once what belongs to it is there.
        for (suffix in SIDE_FILES + "") {
            val source = File(current.path + suffix)
            if (!source.isFile) continue
            val draft = File(target.path + suffix + ".part")
            source.copyTo(draft, overwrite = true)
            renameFile(draft.absolutePath, target.absolutePath + suffix)
        }
        target.absolutePath
    }

    override suspend fun prune(suffix: String, count: Int) = withContext(Dispatchers.IO) {
        File(dataDir, COLLECTIONS_BACKUPS).listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(suffix) }
            .sortedByDescending { it.name }
            .drop(count)
            .forEach { it.delete() }
    }

    override suspend fun receive(archive: StagedArchive, budget: Long): Boolean {
        discard()
        createDirectories(aside.absolutePath)
        return archive.extract(aside.absolutePath, budget)
    }

    override suspend fun isReceivedSound(): Boolean =
        withContext(Dispatchers.IO) { isSoundDatabase(received.absolutePath) }

    override suspend fun openReceived(): CollectionsStore = SqlCollectionsStore(readOnlyDriver(received.absolutePath))

    override suspend fun adopt(appliedAt: String) = withContext(Dispatchers.IO) {
        // The identifier comes first, so that what a conversion changes is written by this device too.
        writableDriver(received.absolutePath).use { it.run(NEW_WRITER, emptyList()) }
        migrateDatabase(received.absolutePath, GeneratedMigrations.collections, appliedAt)
        writableDriver(received.absolutePath).use { driver ->
            EXCHANGE_MEMORY.forEach { driver.run("DELETE FROM $it", emptyList()) }
        }
        makeSingleFile(received.absolutePath)
    }

    override suspend fun install(sound: Boolean) = withContext(Dispatchers.IO) {
        if (sound) makeSingleFile(current.absolutePath)
        // A log left beside the new database would be applied to it.
        SIDE_FILES.forEach { deleteFile(current.absolutePath + it) }
        beforeSwap()
        renameFile(received.absolutePath, current.absolutePath)
        aside.deleteRecursively()
        Unit
    }

    override suspend fun discard() = withContext(Dispatchers.IO) {
        aside.deleteRecursively()
        Unit
    }

    private fun writeZip(manifestJson: String, out: OutputStream) {
        val scratch = Files.createTempDirectory("mind-collections-export-").toFile()
        try {
            val snapshot = File(scratch, DATABASE)
            vacuumInto(File(dataDir, DATABASE).absolutePath, snapshot.absolutePath)
            ZipOutputStream(out).use { zip ->
                zip.putText("manifest.json", manifestJson)
                zip.putFile(DATABASE, snapshot)
            }
        } finally {
            scratch.deleteRecursively()
        }
    }
}
