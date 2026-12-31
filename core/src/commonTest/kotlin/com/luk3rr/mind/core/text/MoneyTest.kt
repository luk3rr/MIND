/*
 * Filename: MoneyTest.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneyTest {
    @Test
    fun zeroStaysZero() {
        assertEquals("US$ 0,00", dollars(0.0))
        assertEquals("US$ 0,00", dollars(-0.0))
        assertEquals("US$ 0,0000", fineDollars(0.0))
    }

    @Test
    fun fromOneCentUpTwoDecimalsAreEnough() {
        assertEquals("US$ 0,01", dollars(0.01))
        assertEquals("US$ 0,01", dollars(0.0123))
        assertEquals("US$ 0,02", dollars(0.015000001))
        assertEquals("US$ 1,23", dollars(1.2345))
        assertEquals("US$ 2,00", dollars(1.999))
        assertEquals("US$ 1234567,89", dollars(1234567.891))
    }

    @Test
    fun underOneCentTwoSignificantDigitsAreShown() {
        assertEquals("US$ 0,0099", dollars(0.0099))
        assertEquals("US$ 0,005", dollars(0.005))
        assertEquals("US$ 0,0004", dollars(0.0004))
        assertEquals("US$ 0,0000037", dollars(0.0000037))
        assertEquals("US$ 0,00012", dollars(0.000123456))
    }

    @Test
    fun aValueThatRoundsUpToOneCentIsWrittenAsOneCent() {
        assertEquals("US$ 0,01", dollars(0.009999999))
        assertEquals("US$ 0,0001", fineDollars(0.000099999))
    }

    @Test
    fun aTinyValueIsNeverZero() {
        assertEquals("US$ 0,000000000001", dollars(1e-12))
        assertEquals("< US$ 0,000000000001", dollars(1e-15))
    }

    @Test
    fun theFineAmountsKeepFourDecimalsAndGrowUnderThem() {
        assertEquals("US$ 0,0123", fineDollars(0.0123))
        assertEquals("US$ 1,0005", fineDollars(1.0005))
        assertEquals("US$ 0,0005", fineDollars(0.0005))
        assertEquals("US$ 0,000037", fineDollars(0.000037))
    }

    @Test
    fun aNegativeValueKeepsItsSign() {
        assertEquals("US$ -1,50", dollars(-1.5))
        assertEquals("US$ -0,0004", dollars(-0.0004))
    }
}
