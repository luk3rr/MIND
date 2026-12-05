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
import kotlin.coroutines.cancellation.CancellationException

private const val EXPORTED = "Backup do planejamento salvo."
private const val NOT_SAVED = "Não foi possível salvar o backup"

/** What the person does with the backup of the planning, and what came of the last time. */
class PlanBackupActions(private val api: PlanningBackupApi) {
    /** True while a backup is being read or written: the other actions wait. */
    var busy by mutableStateOf(false)
        private set

    /** What the last backup did. */
    var notice: String? by mutableStateOf(null)
        private set

    /** Why the last backup was refused. */
    var problem: String? by mutableStateOf(null)
        private set

    /** Writes the backup of the planning where the person says through [save]. */
    suspend fun export(save: BackupSaver) = alone {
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

    /** One backup at a time; a file the system refuses is told to the person. */
    private suspend fun alone(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        problem = null
        try {
            action()
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            if (error is CancellationException) throw error
            problem = "$NOT_SAVED: ${error.message}"
        } finally {
            busy = false
        }
    }
}
