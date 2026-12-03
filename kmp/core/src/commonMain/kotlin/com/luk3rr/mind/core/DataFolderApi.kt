/*
 * Filename: DataFolderApi.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.store.FolderGuard
import com.luk3rr.mind.core.store.StoreFactory

private const val NOT_EMPTY = "A pasta não está vazia: nada foi criado nela."

/** Starting from nothing in a data folder, for who has no data to copy. */
interface DataFolderApi {
    /** Whether the folder does not exist or has nothing in it. */
    suspend fun isEmpty(): Boolean

    /** Makes an empty registry of workspaces in an empty folder and marks it as the app's own. */
    suspend fun start(): Result<EmptyOutput>
}

/** For cores that cannot start a folder. */
internal object NoDataFolder : DataFolderApi {
    override suspend fun isEmpty() = false

    override suspend fun start(): Result<EmptyOutput> = fail(ErrorCode.VALIDATION_ERROR, NOT_EMPTY)
}

internal class DataFolderApiImpl(
    private val factory: StoreFactory,
    private val dataDir: String,
    private val folder: FolderGuard,
    private val nowMs: () -> Long,
) : DataFolderApi {
    override suspend fun isEmpty() = factory.folderIsEmpty(dataDir)

    override suspend fun start(): Result<EmptyOutput> {
        // Only an empty folder: nothing that is already there, of this app or another, is ever taken over.
        if (!isEmpty()) return fail(ErrorCode.VALIDATION_ERROR, NOT_EMPTY)
        return try {
            factory.createAppDatabase(dataDir, Iso.format(nowMs()))
            folder.claim()
            Result.Ok(EmptyOutput())
        } catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
            fail(ErrorCode.OPEN_FAILED, "Não foi possível preparar a pasta: ${error.message}")
        }
    }
}
