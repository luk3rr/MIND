/*
 * Filename: CollectionsBackupActions.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.luk3rr.mind.core.CollectionsApi
import com.luk3rr.mind.core.collections.CollectionsImport
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.contract.Result
import kotlin.coroutines.cancellation.CancellationException

private const val EXPORTED = "Backup das coleções salvo."
private const val IMPORTED = "Coleções importadas."
private const val NOT_SAVED = "Não foi possível salvar o backup"
private const val NOT_READ = "Não foi possível ler o backup"

/** A backup of the collections that was examined and waits to be confirmed. */
data class CollectionsOffer(val fileName: String?, val found: CollectionsImport)

/** What the person does with the backup of the collections, and what came of the last time. */
class CollectionsBackupActions(
    private val api: () -> CollectionsApi?,
    /** Shows the collections that were imported. */
    private val imported: (CollectionsView) -> Unit,
) {
    /** True while a backup is being read or written: the other actions wait. */
    var busy by mutableStateOf(false)
        private set

    var notice: String? by mutableStateOf(null)
        private set

    var problem: String? by mutableStateOf(null)
        private set

    var offer: CollectionsOffer? by mutableStateOf(null)
        private set

    /** Writes the backup where the person says through [save]. */
    suspend fun export(save: BackupSaver) = alone(NOT_SAVED) { collections ->
        when (val name = collections.backupFileName()) {
            is Result.Fail -> problem = name.error.message

            is Result.Ok -> {
                var refusal: String? = null
                val saved = save(name.data) { sink ->
                    (collections.exportBackup(sink) as? Result.Fail)?.let { refusal = it.error.message }
                }
                problem = refusal
                notice = if (saved && refusal == null) EXPORTED else null
            }
        }
    }

    /** Examines the backup the person chooses through [choose] and offers to import it. */
    suspend fun choose(choose: BackupChooser) = alone(NOT_READ) { collections ->
        val source = choose() ?: return@alone
        source.use {
            when (val result = collections.prepareImport(it)) {
                is Result.Fail -> problem = result.error.message
                is Result.Ok -> offer = CollectionsOffer(it.name, result.data)
            }
        }
    }

    /** Imports the backup that was offered. */
    suspend fun confirm() = alone(NOT_READ) { collections ->
        offer = null
        when (val result = collections.confirmImport()) {
            is Result.Fail -> {
                collections.cancelImport()
                problem = result.error.message
            }

            is Result.Ok -> {
                imported(result.data.view)
                notice = listOfNotNull(IMPORTED, result.data.keptAt?.let { "As anteriores foram guardadas em $it" })
                    .joinToString(" ")
            }
        }
    }

    suspend fun cancel() = alone(NOT_READ) { collections ->
        offer = null
        collections.cancelImport()
    }

    /** One backup action at a time; a file the system refuses is told to the person. */
    private suspend fun alone(failed: String, action: suspend (CollectionsApi) -> Unit) {
        val collections = api() ?: return
        if (busy) return
        busy = true
        notice = null
        problem = null
        try {
            action(collections)
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            if (error is CancellationException) throw error
            problem = "$failed: ${error.message}"
        } finally {
            busy = false
        }
    }
}
