/*
 * Filename: MaterialFilesTest.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MaterialFilesTest {
    private fun dataDir(): File {
        val dir = Files.createTempDirectory("mind-materials-").toFile()
        for (path in listOf("files/a/original.pdf", "files/b/original.pdf", "workspace.db")) {
            File(dir, "workspaces/study/$path").also { it.parentFile.mkdirs() }.writeText("x")
        }
        return dir
    }

    @Test
    fun onlyTheFolderOfTheDeletedMaterialIsRemoved() = runBlocking {
        val dir = dataDir()
        BundledStoreFactory().deleteMaterialFolder(dir.path, "study", "files/a/original.pdf")
        assertFalse(File(dir, "workspaces/study/files/a").exists())
        assertTrue(File(dir, "workspaces/study/files/b/original.pdf").isFile)
        assertTrue(File(dir, "workspaces/study/workspace.db").isFile)
    }

    @Test
    fun aPathThatIsNotInsideAFolderOfItsOwnRemovesNothing() = runBlocking {
        val dir = dataDir()
        val factory = BundledStoreFactory()
        factory.deleteMaterialFolder(dir.path, "study", "original.pdf")
        factory.deleteMaterialFolder(dir.path, "study", "../outside/original.pdf")
        assertTrue(File(dir, "workspaces/study/workspace.db").isFile)
        assertTrue(File(dir, "workspaces/study/files/a/original.pdf").isFile)
    }
}
