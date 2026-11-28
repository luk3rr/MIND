/*
 * Filename: ContractTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlin.test.Test
import kotlin.test.assertEquals

class ContractTest {
    @Test
    fun versionMatchesTheTypeScriptCore() {
        assertEquals(2, Contract.VERSION)
    }

    @Test
    fun describeMentionsTheVersion() {
        assertEquals("contract v2", Contract.describe())
    }
}
