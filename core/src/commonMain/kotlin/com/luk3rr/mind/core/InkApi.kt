/*
 * Filename: InkApi.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ink.InkDocument
import com.luk3rr.mind.core.ink.InkMark
import com.luk3rr.mind.core.ink.InkService

/** The drawings on the pages of the documents, kept apart from the files. */
interface InkApi {
    /** The marks of a document that are there, the oldest first. */
    suspend fun load(document: InkDocument): Result<List<InkMark>> = Result.Ok(emptyList())

    /** Writes marks as they are now: new ones are added, the others replaced, erased ones marked as such. */
    suspend fun save(document: InkDocument, marks: List<InkMark>): Result<EmptyOutput> = unavailableInk()
}

private fun <T> unavailableInk(): Result<T> =
    fail(ErrorCode.UNSUPPORTED_FILE, "As anotações não estão disponíveis neste aparelho.")

/** For cores that keep no drawings. */
internal object NoInk : InkApi

internal class InkApiImpl(private val service: InkService) : InkApi {
    override suspend fun load(document: InkDocument) = service.load(document)

    override suspend fun save(document: InkDocument, marks: List<InkMark>) = service.save(document, marks)
}
