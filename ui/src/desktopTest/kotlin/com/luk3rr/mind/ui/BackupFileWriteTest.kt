/*
 * Filename: BackupFileWriteTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.ui.app.writeBackupFile
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BackupFileWriteTest {
    private val folder = Files.createTempDirectory("mind-backup-write-").toFile()

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    @Test
    fun completeWriteGivesChosenNameAndLeavesNoDraft() = runBlocking {
        val target = File(folder, "workspace-demo.zip")
        writeBackupFile(target) { it.write("demo bytes".toByteArray(), 10) }
        assertEquals("demo bytes", target.readText())
        assertEquals(listOf("workspace-demo.zip"), folder.list()!!.toList())
    }

    @Test
    fun failureHalfwayLeavesNoIncompleteFile() = runBlocking {
        val target = File(folder, "planning-demo.zip")
        assertFailsWith<IllegalStateException> {
            writeBackupFile(target) {
                it.write("half".toByteArray(), 4)
                error("disk full")
            }
        }
        assertFalse(target.exists())
        assertEquals(emptyList(), folder.list()!!.toList())
    }

    @Test
    fun failureHalfwayKeepsEarlierBackupWithSameName() = runBlocking {
        val target = File(folder, "workspace-demo.zip").apply { writeText("earlier backup") }
        assertFailsWith<IllegalStateException> {
            writeBackupFile(target) {
                it.write("half".toByteArray(), 4)
                error("interrupted")
            }
        }
        assertEquals("earlier backup", target.readText())
        assertEquals(listOf("workspace-demo.zip"), folder.list()!!.toList())
    }

    @Test
    fun completeWriteReplacesEarlierBackupWithSameName() = runBlocking {
        val target = File(folder, "workspace-demo.zip").apply { writeText("earlier backup") }
        writeBackupFile(target) { it.write("new".toByteArray(), 3) }
        assertEquals("new", target.readText())
    }
}
