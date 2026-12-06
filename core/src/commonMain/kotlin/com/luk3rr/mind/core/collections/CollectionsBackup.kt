/*
 * Filename: collections/CollectionsBackup.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.collections

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail

private const val NOTHING_TO_EXPORT = "Ainda não há coleções para exportar."
private const val NO_FILES = "Este aparelho não grava backups."

/** The use cases of the backup of the collections. */
internal class CollectionsBackup(private val session: CollectionsSession, private val archiver: CollectionsArchiver) {
    fun fileName(): Result<String> = Result.Ok(archiver.fileName())

    /** Writes the backup of the collections to [sink]; reading is all it needs. */
    suspend fun export(sink: ByteSink): Result<EmptyOutput> =
        session.alone("Não foi possível exportar as coleções") { database ->
            val files = archiver.copies
            when {
                files == null -> fail(ErrorCode.OPEN_FAILED, NO_FILES)

                !database.exists() -> fail(ErrorCode.VALIDATION_ERROR, NOTHING_TO_EXPORT)

                else -> {
                    files.write(archiver.manifest(database.applied().lastOrNull().orEmpty()), sink)
                    Result.Ok(EmptyOutput())
                }
            }
        }
}
