/*
 * Filename: MentionSearchTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import kotlin.test.Test
import kotlin.test.assertEquals

class MentionSearchTest {
    @Test
    fun whatMatchesAlikeIsOfferedInTheNaturalOrderOfTheNames() {
        val names = listOf("10. Dez", "1. Um", "2. Dois")
        val index =
            MentionIndex(names.mapIndexed { at, name -> MentionTarget(MentionKind.BOOK, "$at", name, "Acervo") })
        assertEquals(listOf("1. Um", "2. Dois", "10. Dez"), index.search("").map { it.name })
    }
}
