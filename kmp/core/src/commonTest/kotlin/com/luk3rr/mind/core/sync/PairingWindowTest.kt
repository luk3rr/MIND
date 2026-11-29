/*
 * Filename: PairingWindowTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PairingWindowTest {
    private var now = 1_000L
    private var drawn = 0
    private val window = PairingWindow({ now }, { "secret-${++drawn}" })

    @Test
    fun `a closed window accepts nothing`() {
        assertFalse(window.isOpen)
        assertFalse(window.accept { it == "secret-1" } != null)
    }

    @Test
    fun `the right secret works once`() {
        val (secret, expiresAt) = window.open()
        assertEquals(now + PAIRING_LIFETIME_MS, expiresAt)
        assertEquals(secret, window.accept { it == secret })
        assertNull(window.accept { it == secret })
        assertFalse(window.isOpen)
    }

    @Test
    fun `the secret expires`() {
        val (secret, _) = window.open()
        now += PAIRING_LIFETIME_MS
        assertNull(window.accept { it == secret })
    }

    @Test
    fun `wrong secrets close the window even before the right one comes`() {
        val (secret, _) = window.open()
        repeat(PAIRING_MAX_ATTEMPTS) { assertNull(window.accept { given -> given == "wrong-$it" }) }
        assertNull(window.accept { it == secret })
    }

    @Test
    fun `a new secret replaces the old one and resets the attempts`() {
        val (first, _) = window.open()
        repeat(PAIRING_MAX_ATTEMPTS - 1) { window.accept { false } }
        val (second, _) = window.open()
        assertNull(window.accept { it == first })
        assertEquals(second, window.accept { it == second })
    }

    @Test
    fun `the check sees the secret and is the only way to learn a match`() {
        val (secret, _) = window.open()
        var seen: String? = null
        assertEquals(
            secret,
            window.accept {
                seen = it
                true
            },
        )
        assertEquals(secret, seen)
    }

    @Test
    fun `texts compare without stopping at the first difference`() {
        assertTrue(sameText("abc", "abc"))
        assertFalse(sameText("abc", "abd"))
        assertFalse(sameText("abc", "ab"))
    }

    @Test
    fun `texts that differ only in length are different`() {
        val (secret, _) = window.open()
        assertNull(window.accept { it == secret + "x" })
        assertNull(window.accept { it == secret.dropLast(1) })
    }
}
