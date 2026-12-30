/*
 * Filename: DroppedTreeTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.ui.app.droppedTree
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DroppedTreeTest {
    private val temporary = mutableListOf<File>()

    @AfterTest
    fun cleanUp() {
        temporary.forEach { it.deleteRecursively() }
    }

    private fun tree(): File {
        val root = Files.createTempDirectory("multi-import").toFile().also { temporary += it }
        File(root, "a.pdf").writeText("a")
        File(root, "nota.exe").writeText("x")
        File(root, "sub/deep").mkdirs()
        File(root, "sub/b.DOCX").writeText("b")
        File(root, "sub/deep/c.md").writeText("c")
        return root
    }

    @Test
    fun aDroppedFolderIsWalkedWithItsSubfoldersAndKeepsOnlyTheAcceptedFormats() {
        val result = droppedTree(listOf(tree()), listOf("pdf", "docx", "md", "txt"))
        assertEquals(listOf("a.pdf", "b.DOCX", "c.md"), result.items.map { it.name })
        assertFalse(result.truncated)
    }

    @Test
    fun aDroppedFileIsKeptAsItIsSoAnUnsupportedOneIsRefusedWithAMessage() {
        val root = tree()
        val result = droppedTree(listOf(File(root, "nota.exe")), listOf("pdf"))
        assertEquals(listOf("nota.exe"), result.items.map { it.name })
    }

    @Test
    fun aFolderWithTooManyFilesIsCutAndSaysSo() {
        val root = tree()
        val result = droppedTree(listOf(root), listOf("pdf", "docx", "md"), limit = 2)
        assertEquals(2, result.items.size)
        assertTrue(result.truncated)
    }

    @Test
    fun symbolicLinksAreNotFollowed() {
        val root = tree()
        val outside = Files.createTempDirectory("multi-outside").toFile().also { temporary += it }
        File(outside, "secret.pdf").writeText("s")
        Files.createSymbolicLink(File(root, "link").toPath(), outside.toPath())
        val result = droppedTree(listOf(root), listOf("pdf", "docx", "md"))
        assertFalse(result.items.any { it.name == "secret.pdf" })
    }

    @Test
    fun theBytesOfADroppedFileAreReadOnlyWhenAsked() = runTest {
        val root = tree()
        val result = droppedTree(listOf(File(root, "a.pdf")), listOf("pdf"))
        assertEquals("a", result.items.single().read().decodeToString())
    }

    @Test
    fun theFilesOfADroppedFolderComeInTheNaturalOrderOfTheirNames() {
        val root = Files.createTempDirectory("multi-order").toFile().also { temporary += it }
        listOf("10. dez.pdf", "1. um.pdf", "2. dois.pdf").forEach { File(root, it).writeText("x") }
        val result = droppedTree(listOf(root), listOf("pdf"))
        assertEquals(listOf("1. um.pdf", "2. dois.pdf", "10. dez.pdf"), result.items.map { it.name })
    }
}
