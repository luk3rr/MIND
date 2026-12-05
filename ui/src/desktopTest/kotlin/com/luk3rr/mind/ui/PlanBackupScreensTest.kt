/*
 * Filename: PlanBackupScreensTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.ui.app.BackupSaver
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlanBackupScreensTest {
    private val written = mutableListOf<String>()

    private val saver: BackupSaver = { name, write ->
        write(object : ByteSink {
            override suspend fun write(bytes: ByteArray, length: Int) {
                written += name + ":" + bytes.decodeToString(0, length)
            }
        })
        true
    }

    private fun ComposeUiTest.open(planning: ScriptedPlanning, save: BackupSaver? = saver, width: Int = 1100) {
        show(ScriptedCore(ScriptedStudy(cards(1)), planning = planning), width = width, saveBackup = save)
        goTo(Section.PLANO)
        waitForIdle()
    }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    @Test
    fun thePlanningIsExportedToTheFileThePersonNames() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null))

        press("plan-more")
        press("plan-export")

        assertEquals(listOf("mind-planejamento-1999-01-15.zip:zip"), written)
        onNodeWithTag("plan-backup-notice").assertTextContains("Backup do planejamento salvo.", substring = true)
    }

    @Test
    fun aReadOnlyPlanningCanBeExported() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null, writable = false), width = 500)

        press("plan-more")
        press("plan-export")

        assertEquals(1, written.size)
    }

    @Test
    fun aRefusedExportSaysWhy() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null).also { it.refuseBackup = "Disco cheio." })

        press("plan-more")
        press("plan-export")

        onNodeWithTag("plan-backup-error").assertTextContains("Disco cheio.", substring = true)
        onNodeWithTag("plan-backup-notice").assertDoesNotExist()
    }

    @Test
    fun aFileThatCannotBeWrittenSaysWhy() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null), save = { _, _ -> throw IllegalStateException("sem permissão") })

        press("plan-more")
        press("plan-export")

        onNodeWithTag("plan-backup-error").assertTextContains("sem permissão", substring = true)
    }

    @Test
    fun withoutASaverThereIsNoMenu() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null), save = null)

        onNodeWithTag("plan-more").assertDoesNotExist()
    }
}
