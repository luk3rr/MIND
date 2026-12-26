/*
 * Filename: PlanBackupScreensTest.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.backup.ByteSource
import com.luk3rr.mind.core.planning.PlanningCounts
import com.luk3rr.mind.ui.app.BackupChooser
import com.luk3rr.mind.ui.app.BackupSaver
import com.luk3rr.mind.ui.app.Section
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
@Suppress("TooManyFunctions") // one test per behaviour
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

    private val chooser: BackupChooser = {
        object : ByteSource {
            override val name = "plano.zip"

            override suspend fun read(buffer: ByteArray) = -1

            override fun close() = Unit
        }
    }

    private fun ComposeUiTest.open(planning: ScriptedPlanning, save: BackupSaver? = saver, width: Int = 1100) {
        val core = ScriptedCore(ScriptedStudy(cards(1)), planning = planning)
        show(core, width = width, saveBackup = save, chooseBackup = chooser.takeIf { save != null })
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
    fun withoutFileDialogsThereIsNoWayToBackUp() = runComposeUiTest {
        open(ScriptedPlanning(), save = null)

        onNodeWithTag("plan-more").assertDoesNotExist()
        onNodeWithTag("plan-import-here").assertDoesNotExist()
    }

    @Test
    fun importingOverAPlanningComparesBothAndReplacesIt() = runComposeUiTest {
        val planning = ScriptedPlanning("Álgebra" to null, "Biologia" to 5)
        planning.offered = planning.offered.copy(current = PlanningCounts(2, 0, 0))
        open(planning)
        press("plan-advance")

        press("plan-more")
        press("plan-import")
        onNodeWithText("Substituir o planejamento?").assertIsDisplayed()
        onNodeWithTag("import-origin").assertTextContains("plano.zip, exportado em 10/01/1999", substring = true)
        onNodeWithText("Aqui", ignoreCase = true).assertIsDisplayed()
        press("import-confirm")

        assertEquals(listOf("prepare", "confirm"), planning.imports)
        onNodeWithTag("open-board-n0").assertIsDisplayed()
        onNodeWithTag("plan-undo").assertDoesNotExist()
        onNodeWithTag("plan-backup-notice").assertTextContains("planning-backups/copy.zip", substring = true)
    }

    @Test
    fun givingUpAnImportChangesNothing() = runComposeUiTest {
        val planning = ScriptedPlanning("Álgebra" to null)
        planning.offered = planning.offered.copy(current = PlanningCounts(1, 0, 0))
        open(planning, width = 500)

        press("plan-more")
        press("plan-import")
        press("import-cancel")

        assertEquals(listOf("prepare", "cancel"), planning.imports)
        onNodeWithTag("open-board-s0").assertExists()
        onNodeWithTag("import-confirm").assertDoesNotExist()
    }

    @Test
    fun escClosesThePreviewOfAPlanImport() = runComposeUiTest {
        val planning = ScriptedPlanning("Álgebra" to null)
        planning.offered = planning.offered.copy(current = PlanningCounts(1, 0, 0))
        open(planning, width = 500)
        press("plan-more")
        press("plan-import")
        escCloses("import-cancel")
    }

    @Test
    fun anEmptyPlanningImportsWithNothingToReplace() = runComposeUiTest {
        val planning = ScriptedPlanning()
        open(planning)

        press("plan-import-here")
        onNodeWithText("Importar o planejamento?").assertIsDisplayed()
        onNodeWithText("Aqui", ignoreCase = true).assertDoesNotExist()
        press("import-confirm")

        onNodeWithTag("open-board-n0").assertIsDisplayed()
        onNodeWithTag("plan-backup-notice").assertTextContains("Planejamento importado.", substring = true)
    }

    @Test
    fun aPlanningThatDoesNotOpenCanBeReplacedByABackup() = runComposeUiTest {
        val planning = ScriptedPlanning(failLoad = true)
        planning.offered = planning.offered.copy(unreadable = true)
        open(planning)

        press("plan-import-here")
        onNodeWithTag("import-text").assertTextContains("não pode ser lido", substring = true)
        press("import-confirm")

        onNodeWithTag("open-board-n0").assertIsDisplayed()
    }

    @Test
    fun aRefusedFileSaysWhyAndNothingIsOffered() = runComposeUiTest {
        open(ScriptedPlanning("Álgebra" to null).also { it.refuseBackup = "O arquivo não é um .zip válido." })

        press("plan-more")
        press("plan-import")

        onNodeWithTag("plan-backup-error").assertTextContains("não é um .zip", substring = true)
        onNodeWithTag("import-confirm").assertDoesNotExist()
    }
}
