/*
 * Filename: ClassifierTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.analysis

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ClassifierTest {
    @Test
    fun theWindowsOverlapAndTheLastOneEndsWithTheMaterial() {
        assertEquals(emptyList(), windowsOf(0))
        assertEquals(listOf(0..4), windowsOf(5))
        assertEquals(listOf(0..11), windowsOf(12))
        assertEquals(listOf(0..11, 10..21, 20..25), windowsOf(26))
        assertEquals(listOf(0..0, 1..1), windowsOf(2, size = 1, overlap = 3))
    }

    @Test
    fun aChunkInTwoWindowsTakesTheVerdictNearestToAMiddle() {
        fun say(index: Int, role: String, starts: Boolean = false) = Verdict(index, role, starts)
        val first = WindowResult(0, 3, listOf(say(0, "other"), say(1, "concept"), say(2, "example")))
        val second = WindowResult(
            1,
            3,
            listOf(say(0, "commentary", true), say(1, "other"), say(1, "concept"), say(7, "concept")),
        )
        val merged = mergeWindows(listOf(first, second), 5)
        assertEquals(listOf("other", "concept", "other", null, null), merged.map { it.role })
        assertEquals(listOf(true, false, false, true, true), merged.map { it.startsUnit })
        assertEquals(listOf(1, 1, 1, 2, 3), merged.map { it.unit })
    }

    @Test
    fun theSubjectIsTidiedAndCut() {
        assertNull(cleanSubject(null))
        assertNull(cleanSubject(" \n "))
        assertEquals("Biologia: células", cleanSubject("  Biologia:\n   células  "))
        assertEquals(200, cleanSubject("a".repeat(250))?.length)
    }

    private fun parse(text: String) = parseClassifyBatch(Json.parseToJsonElement(text))

    @Test
    fun anAnswerOutsideTheSchemaIsRefused() {
        val ok = parse("""{"subject":null,"chunks":[{"index":0,"role":"concept","starts_unit":true}]}""")
        assertNull(ok.subject)
        assertEquals(Verdict(0, "concept", true), ok.chunks.single())
        listOf(
            "[]",
            """{"chunks":[]}""",
            """{"subject":1,"chunks":[]}""",
            """{"subject":"s"}""",
            """{"subject":"s","chunks":[1]}""",
            """{"subject":"s","chunks":[{"role":"concept","starts_unit":true}]}""",
            """{"subject":"s","chunks":[{"index":0,"role":"poem","starts_unit":true}]}""",
            """{"subject":"s","chunks":[{"index":0,"role":"concept","starts_unit":"yes"}]}""",
        ).forEach { assertFailsWith<IllegalArgumentException>(it) { parse(it) } }
    }
}
