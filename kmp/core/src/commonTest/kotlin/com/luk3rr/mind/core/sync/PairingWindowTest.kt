/*
 * Filename: PairingWindowTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PairingWindowTest {
    private var now = 1_000L
    private var drawn = 0
    private val window = PairingWindow({ now }, { "secret-${++drawn}" })

    @Test
    fun `a closed window accepts nothing`() {
        assertFalse(window.isOpen)
        assertFalse(window.accept("secret-1"))
    }

    @Test
    fun `the right secret works once`() {
        val (secret, expiresAt) = window.open()
        assertEquals(now + PAIRING_LIFETIME_MS, expiresAt)
        assertTrue(window.accept(secret))
        assertFalse(window.accept(secret))
        assertFalse(window.isOpen)
    }

    @Test
    fun `the secret expires`() {
        val (secret, _) = window.open()
        now += PAIRING_LIFETIME_MS
        assertFalse(window.accept(secret))
    }

    @Test
    fun `wrong secrets close the window even before the right one comes`() {
        val (secret, _) = window.open()
        repeat(PAIRING_MAX_ATTEMPTS) { assertFalse(window.accept("wrong-$it")) }
        assertFalse(window.accept(secret))
    }

    @Test
    fun `a new secret replaces the old one and resets the attempts`() {
        val (first, _) = window.open()
        repeat(PAIRING_MAX_ATTEMPTS - 1) { window.accept("wrong") }
        val (second, _) = window.open()
        assertFalse(window.accept(first))
        assertTrue(window.accept(second))
    }

    @Test
    fun `texts that differ only in length are different`() {
        val (secret, _) = window.open()
        assertFalse(window.accept(secret + "x"))
        assertFalse(window.accept(secret.dropLast(1)))
    }
}
