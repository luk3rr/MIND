/*
 * Filename: SourceAcrossPagesTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.authoring

import com.luk3rr.mind.core.Memory
import com.luk3rr.mind.core.contract.ResolveSourceInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.SourceMatch
import com.luk3rr.mind.core.generation.GenerationFactory
import com.luk3rr.mind.core.generation.GenerationRows
import com.luk3rr.mind.core.generation.material
import com.luk3rr.mind.core.store.PageChunk
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.study.MemoryWorkspace
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

private val plain = object : TextNormalizer {
    override fun nfkc(text: String) = text

    override fun nfd(text: String) = text
}

private val pages = mapOf(
    1 to listOf(PageChunk(11, "A membrana é feita de lipídios. O transporte ativo gasta energia e usa proteínas que")),
    2 to listOf(PageChunk(21, "mudam de forma ao receber o fosfato. O transporte passivo não gasta energia.")),
    3 to listOf(PageChunk(31, "Outro assunto, sem relação com o anterior, na terceira página do material.")),
)

/** A quote taken from more than one page is placed on the page where it starts. */
class SourceAcrossPagesTest {
    private val service =
        AuthoringService(plain, { 0L }, com.luk3rr.mind.core.images.ImageService({ error("none") }, { 0L }))
    private val rows = GenerationRows().apply { materials[1] = material(1).copy(kind = "pdf") }

    private suspend fun resolve(page: Int?, lastPage: Int?, text: String): PlacedSource {
        val opened = GenerationFactory(Memory(MemoryWorkspace()), rows).openWorkspace("/data", "one")
        val store = object : WorkspaceStore by opened {
            override suspend fun pageChunks(materialId: Int, page: Int?) = pages[page].orEmpty()
        }
        return assertIs<Result.Ok<PlacedSource>>(
            service.resolveAt(store, ResolveSourceInput(1, 1, page, text, lastPage)),
        ).data
    }

    @Test
    fun aQuoteOnTheSecondPageOfTheRangeIsFoundThereAndStartsThere() = runTest {
        val placed = resolve(1, 2, "O transporte passivo não gasta energia.")
        assertEquals(SourceMatch.FULL, placed.source.match)
        assertEquals(21, placed.source.chunkId)
        assertEquals(2, placed.page)
    }

    @Test
    fun aQuoteThatCrossesThePageBreakIsWholeAndStartsOnTheFirstPage() = runTest {
        val placed = resolve(1, 2, "usa proteínas que mudam de forma ao receber o fosfato.")
        assertEquals(SourceMatch.FULL, placed.source.match)
        assertEquals(11, placed.source.chunkId)
        assertEquals(1, placed.page)
    }

    @Test
    fun withoutALastPageOnlyThePageAskedIsSearched() = runTest {
        val placed = resolve(1, null, "O transporte passivo não gasta energia.")
        assertEquals(SourceMatch.NONE, placed.source.match)
        assertNull(placed.page)
    }

    @Test
    fun aQuoteThatLeavesTheRangeIsOnlyPartiallyFound() = runTest {
        val placed =
            resolve(1, 2, "O transporte passivo não gasta energia. Mas nada disto está no material de verdade.")
        assertEquals(SourceMatch.PARTIAL, placed.source.match)
        assertEquals(2, placed.page)
    }
}
