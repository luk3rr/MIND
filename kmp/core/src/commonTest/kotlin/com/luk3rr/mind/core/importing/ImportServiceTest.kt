/*
 * Filename: ImportServiceTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.importing

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImportPreview
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RowStatus
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FILE =
    "subtipo,frente,verso,topico\n" +
        "pergunta_resposta,Capital da França?,Paris.,Geografia\n" +
        "pergunta_resposta,Capital da Itália?,Roma.,Geografia\n" +
        "pergunta_resposta, capital da frança? ,Outra vez,\n" +
        "lacuna,Sem lacuna,,\n"

class ImportServiceTest {
    private var now = 0L
    private var issued = 0
    private val service = ImportService(
        TextNormalizer.None,
        { now },
        IdSource { "token-${++issued}" },
        ImportFormats.None,
        ImageService({ null }, { now }),
    )

    private suspend fun preview(store: MemoryWorkspace, text: String = FILE): ImportPreview =
        assertIs<Result.Ok<ImportPreview>>(
            service.preview(store, 1, ImportKind.CARD, "cartoes.csv", text.encodeToByteArray()),
        ).data

    @Test
    fun theRowsAreJudgedAndTheRepeatedOnesInTheFileAreMarked() = runTest {
        val shown = preview(MemoryWorkspace())
        assertEquals(listOf(2, 3, 4, 5), shown.rows.map { it.line })
        assertEquals(
            listOf(RowStatus.VALID, RowStatus.VALID, RowStatus.DUPLICATE, RowStatus.ERROR),
            shown.rows.map {
                it.status
            },
        )
        assertEquals("Repetida: igual à linha 2 do arquivo.", shown.rows[2].problem)
        assertEquals(listOf("Geografia"), shown.newTopics)
        assertEquals(1, shown.totals.errors)
        assertTrue(!shown.truncated)
    }

    @Test
    fun theConfirmationStoresTheValidRowsAndTheDuplicatesTheLinesAskFor() = runTest {
        val store = MemoryWorkspace()
        val shown = preview(store)
        val outcome = assertIs<Result.Ok<com.luk3rr.mind.core.contract.ImportOutcome>>(
            service.commit(store, 1, shown.token, listOf(4)),
        ).data
        assertEquals(3, outcome.imported)
        assertEquals(0, outcome.skippedDuplicates)
        assertEquals(1, outcome.skippedErrors)
        assertEquals(listOf("import", "import", "import"), store.authored.map { it.origin })
        assertEquals("{\"front\":\"capital da frança?\",\"back\":\"Outra vez\"}", store.authored.last().payloadJson)
        // A used-up preview cannot be confirmed twice.
        assertEquals(
            ErrorCode.IMPORT_EXPIRED,
            assertIs<Result.Fail>(service.commit(store, 1, shown.token, emptyList())).error.code,
        )
    }

    @Test
    fun pagesAreCutByStatusAndThrowingThePreviewAwayEndsIt() = runTest {
        val store = MemoryWorkspace()
        val shown = preview(store)
        val valid = assertIs<Result.Ok<com.luk3rr.mind.core.contract.RowPage>>(
            service.rows(1, shown.token, RowStatus.VALID, 0, 1),
        ).data
        assertEquals(1, valid.rows.size)
        assertEquals(2, valid.total)
        service.discard(1, shown.token)
        assertIs<Result.Fail>(service.rows(1, shown.token, null, 0, 10))
        assertEquals(
            ErrorCode.IMPORT_EXPIRED,
            assertIs<Result.Fail>(service.prepare(store, 1, shown.token, emptyList())).error.code,
        )
    }

    @Test
    fun aPreviewExpiresAfterFifteenMinutesAndOnlyFiveWait() = runTest {
        val store = MemoryWorkspace()
        val first = preview(store)
        now = 16 * 60_000L
        assertIs<Result.Fail>(service.rows(1, first.token, null, 0, 10))
        val tokens = (1..6).map { preview(store).token }
        assertIs<Result.Fail>(service.rows(1, tokens.first(), null, 0, 10))
        assertIs<Result.Ok<*>>(service.rows(1, tokens.last(), null, 0, 10))
    }

    @Test
    fun aFileTheCoreCannotReadIsRefusedWithItsMessage() = runTest {
        val store = MemoryWorkspace()
        val missing = service.preview(store, 1, ImportKind.CARD, "x.csv", "frente,topico\nA,B\n".encodeToByteArray())
        assertEquals(
            "Colunas obrigatórias ausentes: verso. Baixe o template de cartões.",
            assertIs<Result.Fail>(missing).error.message,
        )
        val wrong = service.preview(store, 1, ImportKind.CARD, "x.txt", ByteArray(0))
        assertEquals(ErrorCode.UNSUPPORTED_FILE, assertIs<Result.Fail>(wrong).error.code)
        val zip = service.preview(store, 1, ImportKind.CARD, "x.zip", ByteArray(4))
        assertEquals(ErrorCode.IMPORT_FILE_INVALID, assertIs<Result.Fail>(zip).error.code)
        assertNull((missing as Result.Fail).error.fields)
    }

    @Test
    fun theTemplatesAreWrittenInBothFormatsOrTheXlsxIsLeftToThePlatform() {
        assertTrue(service.template(ImportKind.QUESTION, TemplateFormat.CSV).decodeToString().contains("enunciado"))
        assertTrue(runCatching { service.template(ImportKind.CARD, TemplateFormat.XLSX) }.isFailure)
    }
}
