/*
 * Filename: BackupScreenTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import kotlin.test.Test
import kotlin.test.assertEquals

private fun source() = object : ByteSource {
    private var done = false

    override suspend fun read(buffer: ByteArray): Int {
        if (done) return -1
        done = true
        "zip".encodeToByteArray().copyInto(buffer)
        return 3
    }

    override fun close() = Unit
}

@OptIn(ExperimentalTestApi::class)
class BackupScreenTest {
    private fun androidx.compose.ui.test.ComposeUiTest.workspaces(
        backup: ScriptedBackup,
        saver: com.luk3rr.mind.ui.app.BackupSaver? = null,
        chooser: com.luk3rr.mind.ui.app.BackupChooser? = null,
    ) {
        setContent {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier) {
                com.luk3rr.mind.ui.app.MindApp(
                    { ScriptedCore(ScriptedStudy(cards(1)), backup = backup) },
                    "/data",
                    { NOW },
                    { 0 },
                    saveBackup = saver,
                    chooseBackup = chooser,
                )
            }
        }
        onNodeWithText("Abrir").performClick()
        waitForIdle()
    }

    @Test
    fun aWorkspaceIsExportedToTheFileThePersonNames() = runComposeUiTest {
        val backup = ScriptedBackup()
        val written = mutableListOf<String>()
        workspaces(backup, saver = { name, write ->
            val sink = object : ByteSink {
                override suspend fun write(bytes: ByteArray, length: Int) {
                    written += name + ":" + bytes.decodeToString(0, length)
                }
            }
            write(sink)
            true
        })
        chooseFromMenu("workspace-more-1", "export-1")
        waitForIdle()
        assertEquals(listOf("mind-biologia-2026-03-10.zip:zip"), written)
        onNodeWithTag("backup-notice").assertTextContains("Backup salvo.", substring = true)
    }

    @Test
    fun aRefusedExportSaysWhy() = runComposeUiTest {
        workspaces(ScriptedBackup(refuse = "Este aparelho não grava backups."), saver = { _, write ->
            write(object : ByteSink {
                override suspend fun write(bytes: ByteArray, length: Int) = Unit
            })
            true
        })
        chooseFromMenu("workspace-more-1", "export-1")
        waitForIdle()
        onNodeWithTag("backup-error").assertTextContains("Este aparelho não grava backups.", substring = true)
    }

    @Test
    fun aChosenBackupBecomesAWorkspaceAndTheListIsReadAgain() = runComposeUiTest {
        val backup = ScriptedBackup()
        workspaces(backup, chooser = { source() })
        onNodeWithTag("backup-import").performClick()
        waitForIdle()
        assertEquals(listOf("import:3"), backup.calls)
        onNodeWithTag("backup-notice").assertTextContains("importado", substring = true)
    }

    @Test
    fun aBackupTheCoreRefusesSaysWhy() = runComposeUiTest {
        workspaces(ScriptedBackup(refuse = "O arquivo não é um .zip válido."), chooser = { source() })
        onNodeWithTag("backup-import").performClick()
        waitForIdle()
        onNodeWithTag("backup-error").assertIsDisplayed()
    }

    @Test
    fun withoutAChooserAndASaverThereIsNoWayToBackUp() = runComposeUiTest {
        workspaces(ScriptedBackup())
        onNodeWithTag("backup-import").assertDoesNotExist()
        onNodeWithTag("export-1").assertDoesNotExist()
    }
}
