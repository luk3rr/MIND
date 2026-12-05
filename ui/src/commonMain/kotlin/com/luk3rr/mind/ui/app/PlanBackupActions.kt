/*
 * Filename: PlanBackupActions.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.PlanningBackupApi
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanView
import com.luk3rr.mind.core.planning.PlanningImport
import kotlin.coroutines.cancellation.CancellationException

private const val EXPORTED = "Backup do planejamento salvo."
private const val IMPORTED = "Planejamento importado."
private const val NOT_SAVED = "Não foi possível salvar o backup"
private const val NOT_READ = "Não foi possível ler o backup"

/** A backup that was examined and waits to be confirmed. */
data class ImportOffer(val fileName: String?, val found: PlanningImport)

/** What the person does with the backup of the planning, and what came of the last time. */
class PlanBackupActions(
    private val api: PlanningBackupApi,
    /** Shows the planning that was imported, without anything that belonged to the one before. */
    private val imported: (PlanView) -> Unit,
    /** Reads the planning again, after an import that failed half way. */
    private val reload: suspend () -> Unit,
) {
    /** True while a backup is being read or written: the other actions wait. */
    var busy by mutableStateOf(false)
        private set

    /** What the last backup did. */
    var notice: String? by mutableStateOf(null)
        private set

    /** Why the last backup was refused. */
    var problem: String? by mutableStateOf(null)
        private set

    var offer: ImportOffer? by mutableStateOf(null)
        private set

    /** Writes the backup of the planning where the person says through [save]. */
    suspend fun export(save: BackupSaver) = alone(NOT_SAVED) {
        when (val name = api.backupFileName()) {
            is Result.Fail -> problem = name.error.message

            is Result.Ok -> {
                var refusal: String? = null
                val saved = save(name.data) { sink ->
                    (api.exportBackup(sink) as? Result.Fail)?.let { refusal = it.error.message }
                }
                problem = refusal
                notice = if (saved && refusal == null) EXPORTED else null
            }
        }
    }

    /** Examines the backup the person chooses through [choose] and offers to import it. */
    suspend fun choose(choose: BackupChooser) = alone(NOT_READ) {
        val source = choose() ?: return@alone
        source.use {
            when (val result = api.prepareImport(it)) {
                is Result.Fail -> problem = result.error.message
                is Result.Ok -> offer = ImportOffer(it.name, result.data)
            }
        }
    }

    /** Imports the backup that was offered. */
    suspend fun confirm() = alone(NOT_READ) {
        offer = null
        when (val result = api.confirmImport()) {
            is Result.Fail -> {
                api.cancelImport()
                reload()
                problem = result.error.message
            }

            is Result.Ok -> {
                imported(result.data.plan)
                notice = listOfNotNull(IMPORTED, result.data.keptAt?.let { "O anterior foi guardado em $it" })
                    .joinToString(" ")
            }
        }
    }

    suspend fun cancel() = alone(NOT_READ) {
        offer = null
        api.cancelImport()
    }

    /** One backup action at a time; a file the system refuses is told to the person. */
    private suspend fun alone(failed: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        problem = null
        try {
            action()
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            if (error is CancellationException) throw error
            problem = "$failed: ${error.message}"
        } finally {
            busy = false
        }
    }
}
