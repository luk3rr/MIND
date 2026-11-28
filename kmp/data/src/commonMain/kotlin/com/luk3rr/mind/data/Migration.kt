/*
 * Filename: Migration.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

/** One SQL migration file: its name (the id in `_migrations`) and its statements. */
data class Migration(val id: String, val sql: String)
