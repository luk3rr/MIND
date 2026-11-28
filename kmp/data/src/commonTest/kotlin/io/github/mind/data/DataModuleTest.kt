/*
 * Filename: DataModuleTest.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package io.github.mind.data

import kotlin.test.Test
import kotlin.test.assertEquals

class DataModuleTest {
    @Test
    fun moduleHasAName() {
        assertEquals("data", DataModule.NAME)
    }
}
