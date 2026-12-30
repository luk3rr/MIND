/*
 * Filename: NaturalKeyTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.listing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NaturalKeyTest {
    private fun sorted(vararg names: String) = names.reversed().sortedWith(NaturalOrder)

    private fun assertOrder(vararg names: String) {
        assertEquals(names.toList(), sorted(*names))
        assertEquals(names.toList(), names.toList().shuffled(kotlin.random.Random(1)).sortedByName { it })
    }

    @Test
    fun aLeadingNumberCountsByItsValue() {
        assertOrder("1. Um", "2. Dois", "10. Dez", "11. Onze", "100. Cem")
        assertOrder("1 - a", "2 - b", "10 - c")
        assertOrder("01 - a", "02 - b", "10 - c")
    }

    @Test
    fun aNumberInTheMiddleCountsByItsValueToo() {
        assertOrder("Capítulo 2", "Capítulo 10", "Capítulo 10.2", "Capítulo 10.10")
        assertOrder("v2 parte 9", "v2 parte 10", "v10 parte 1")
    }

    @Test
    fun leadingZerosOnlyDecideBetweenOtherwiseEqualNames() {
        assertOrder("1", "01", "001", "2")
        assertOrder("01 - Alfa", "1 - Beta")
        assertOrder("a1b2", "a01b2", "a1b3")
    }

    @Test
    fun veryLongNumbersDoNotOverflow() {
        val big = "9".repeat(60)
        assertOrder("18446744073709551615", "18446744073709551616", big, "1$big")
    }

    @Test
    fun caseAndAccentsAreIgnoredAndOnlyBreakTies() {
        assertOrder("Álgebra", "biologia", "Cálculo 2", "calculo 10", "Zoologia")
        assertOrder("Acao", "Ação", "acao 2")
        assertTrue(NaturalOrder.compare("Aula", "aula") < 0)
        assertEquals(0, NaturalOrder.compare("Aula 1", "Aula 1"))
    }

    @Test
    fun namesStartingWithANumberComeBeforeTheOthersAndShorterNamesFirst() {
        assertOrder("2. Intro", "10. Fim", "Anexo", "Capítulo", "Capítulo 1", "Capítulos")
        assertOrder("", "1", "a")
    }
}
