/*
 * Filename: OriginalsTest.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** The materials of one workspace, over a log that only knows rows of its own. */
private class MaterialsLog(inner: ChangeLog) : ChangeLog by inner {
    val rows = mutableListOf<OriginalRow>()
    val cache = mutableMapOf<String, CachedOriginal>()

    override fun originals() = rows.toList()

    override fun setOriginal(uid: String, storedPath: String, sha256: String, size: Long): Boolean {
        val index = rows.indexOfFirst { it.uid == uid && it.storedPath == storedPath && !it.deleted }
        if (index < 0 || (rows[index].sha256 == sha256 && rows[index].size == size)) return false
        rows[index] = rows[index].copy(sha256 = sha256, size = size)
        return true
    }

    override fun cachedOriginals() = cache.toMap()

    override fun cacheOriginal(original: CachedOriginal) {
        cache[original.storedPath] = original
    }
}

private class OneWorkspace(val log: ChangeLog) : WorkspaceCatalog {
    override suspend fun list() = listOf(WORKSPACE)

    override suspend fun create(name: String) = error("not here")

    override suspend fun <T> exchanging(workspace: LocalWorkspace, block: (ChangeLog) -> T) = block(log)

    override suspend fun <T> closed(workspace: LocalWorkspace, block: suspend () -> T) = block()

    override suspend fun delete(workspace: LocalWorkspace) = error("not here")
}

/** Files in memory: path to content and date; counts how often each one is read whole. */
private class MemoryOriginals : OriginalFiles {
    val files = mutableMapOf<String, Pair<String, Long>>()
    val reads = mutableMapOf<String, Int>()

    override suspend fun stat(folder: String, storedPath: String) =
        files[storedPath]?.let { (content, date) -> FileStat(content.length.toLong(), date) }

    override suspend fun hash(folder: String, storedPath: String): String {
        reads[storedPath] = (reads[storedPath] ?: 0) + 1
        return "hash-of-" + files.getValue(storedPath).first
    }
}

private val WORKSPACE = LocalWorkspace(1, "Biologia", "bio")

private fun row(uid: String, path: String, sha256: String? = null, deleted: Boolean = false) =
    OriginalRow(uid, uid.hashCode(), "Material $uid", path, sha256, sha256?.let { 1L }, deleted)

class OriginalsTest {
    private val log = MaterialsLog(FakeLog("writer-a", { NOW }))
    private val files = MemoryOriginals()
    private val originals = Originals(OneWorkspace(log), files)

    @Test
    fun aLiveMaterialWithoutAHashGetsTheHashAndSizeOfItsFileHere() = runTest {
        log.rows += row("m1", "files/a/one.pdf")
        files.files["files/a/one.pdf"] = "content-one" to 10L
        assertEquals(1, originals.fill(WORKSPACE))
        assertEquals("hash-of-content-one", log.rows.single().sha256)
        assertEquals(11L, log.rows.single().size)
    }

    @Test
    fun rowsThatAreDeletedHaveAHashLackTheFileOrNameAnotherPlaceAreLeftAlone() = runTest {
        log.rows += row("deleted", "files/a/one.pdf", deleted = true)
        log.rows += row("known", "files/b/two.pdf", sha256 = "hash-from-another-device")
        log.rows += row("missing", "files/c/three.pdf")
        log.rows += row("outside", "../outside.pdf")
        files.files["files/a/one.pdf"] = "one" to 1L
        files.files["files/b/two.pdf"] = "an older two" to 1L
        files.files["../outside.pdf"] = "outside" to 1L
        assertEquals(0, originals.fill(WORKSPACE))
        assertEquals(listOf(null, "hash-from-another-device", null, null), log.rows.map { it.sha256 })
        assertTrue(files.reads.isEmpty())
    }

    @Test
    fun aFileWhoseSizeAndDateDidNotChangeIsNotReadAgain() = runTest {
        files.files["files/a/one.pdf"] = "content-one" to 10L
        log.rows += row("m1", "files/a/one.pdf")
        originals.fill(WORKSPACE)
        // The material arrives again without a hash, as a copy of another device would bring it.
        log.rows[0] = log.rows[0].copy(sha256 = null, size = null)
        originals.fill(WORKSPACE)
        assertEquals(1, files.reads["files/a/one.pdf"])
        assertEquals("hash-of-content-one", log.rows.single().sha256)
        files.files["files/a/one.pdf"] = "content-two" to 20L
        log.rows[0] = log.rows[0].copy(sha256 = null, size = null)
        originals.fill(WORKSPACE)
        assertEquals(2, files.reads["files/a/one.pdf"])
        assertEquals("hash-of-content-two", log.rows.single().sha256)
    }

    @Test
    fun onlyPathsInsideTheFolderOfTheFilesAreOriginals() {
        listOf("files/0a1b/doc.pdf", "files/Biology notes.md", "files/a_b-c/Capítulo 3.pdf").forEach {
            assertTrue(isOriginalPath(it), it)
        }
        listOf(
            "files/images/x.png", "files/images", "files/.incoming/x.part", "files/a/../b.pdf", "files/..",
            "../files/a/b.pdf", "/files/a/b.pdf", "files/a/b/c.pdf", "files/a\\b.pdf", "workspace.db", "files/",
            "files/a/ ",
        ).forEach { assertFalse(isOriginalPath(it), it) }
    }

    @Test
    fun deletingAnOriginalRemovesItsOwnFolderOrTheFileAlone() {
        assertEquals("files/0a1b", originalRemoval("files/0a1b/doc.pdf"))
        assertEquals("files/Biology notes.md", originalRemoval("files/Biology notes.md"))
        assertNull(originalRemoval("files/images/x.png"))
        assertNull(originalRemoval("original.pdf"))
    }
}
