/*
 * Filename: Fixtures.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

/** Reads a frozen fixture of `fixtures/parity/` (for example `contract/items-list.json`). */
expect fun readFixture(path: String): String
