/*
 * Filename: ReaderGuard.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ink.InkMark
import com.luk3rr.mind.core.reader.ReflowSpec
import kotlinx.coroutines.CancellationException

/**
 * Runs [block], a call over a PDF. A failure nobody expected becomes what [failed] makes of its reason instead of
 * reaching the window, which would close the app; it is printed, so that it is not hidden.
 */
internal inline fun <T> survive(failed: (reason: String) -> T, block: () -> T): T = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
    println(failure.stackTraceToString())
    failed(failure.message ?: failure::class.simpleName.orEmpty())
} catch (failure: OutOfMemoryError) {
    println(failure.stackTraceToString())
    failed("falta de memória")
}

/** [survive] for a call that answers with a [Result]: the failure says what could not be done. */
internal inline fun <T> answer(what: String, block: () -> Result<T>): Result<T> =
    survive({ fail(ErrorCode.INTERNAL_ERROR, "Não foi possível $what ($it).") }, block)

/** A [ReaderSource] whose failures are answers, never exceptions. */
@Suppress("TooManyFunctions") // one for each function of the source
internal class GuardedSource(private val source: ReaderSource) : ReaderSource by source {
    override suspend fun info() = answer("abrir o PDF") { source.info() }

    override suspend fun arrange(spec: ReflowSpec, from: Int?) =
        answer("diagramar o livro") { source.arrange(spec, from) }

    override suspend fun outline() = answer("ler o sumário") { source.outline() }

    override suspend fun page(number: Int, scale: Double) =
        answer("desenhar a página $number") { source.page(number, scale) }

    override suspend fun layout(number: Int) = answer("ler o texto da página $number") { source.layout(number) }

    override suspend fun search(text: String) = answer("buscar no PDF") { source.search(text) }

    override suspend fun locate(page: Int, quote: String) = answer("achar o trecho") { source.locate(page, quote) }

    override suspend fun loadInk() = answer("ler os desenhos") { source.loadInk() }

    override suspend fun saveInk(marks: List<InkMark>) = answer("guardar os desenhos") { source.saveInk(marks) }

    override suspend fun savePosition(page: Int, zoom: Float?, continuous: Boolean) =
        survive({}) { source.savePosition(page, zoom, continuous) }

    override suspend fun interact() = survive({}) { source.interact() }

    override suspend fun leave() = survive({}) { source.leave() }

    override suspend fun timer() = survive({ null }) { source.timer() }

    override suspend fun documentSeconds() = survive({ 0 }) { source.documentSeconds() }

    override suspend fun answerMissed(count: Boolean) = survive({}) { source.answerMissed(count) }

    override suspend fun openOriginal(): String? =
        survive({ "Não foi possível abrir o arquivo ($it)." }) { source.openOriginal() }

    override suspend fun close() = survive({}) { source.close() }
}
