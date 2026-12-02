/*
 * Filename: OriginalFilesTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OriginalFilesTest {
    private val root = Files.createTempDirectory("originals").toFile()
    private val workspace = File(root, "workspace").apply { File(this, "files/m1").mkdirs() }
    private val material = File(workspace, "files/m1/a.pdf").apply { writeText("pdf") }
    private val outside = File(root, "secret.txt").apply { writeText("secret") }

    private fun find(storedPath: String) = containedFile(workspace.path, storedPath)

    @Test
    fun onlyAFileInsideTheFilesFolderIsHandedOut() {
        assertEquals(material.toPath().toRealPath().toString(), find("files/m1/a.pdf"))
        File(workspace, "workspace.db").writeText("db")
        assertNull(find("workspace.db"))
        assertNull(find("files/m1"))
        assertNull(find("files/m1/missing.pdf"))
        assertNull(find("files/../../secret.txt"))
        assertNull(find(outside.absolutePath))
        assertNull(find(""))
    }

    @Test
    fun aLinkThatLeadsOutOfTheFolderIsRefused() {
        Files.createSymbolicLink(File(workspace, "files/m1/link.txt").toPath(), outside.toPath())
        assertNull(find("files/m1/link.txt"))
    }

    @Test
    fun theOpenerTellsWhetherTheCommandAcceptedTheFile() {
        if (!File("/bin/sh").exists()) return
        assertTrue(runOpener(listOf("/bin/sh", "-c", "exit 0")))
        assertFalse(runOpener(listOf("/bin/sh", "-c", "exit 3")))
    }
}
