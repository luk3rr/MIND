/*
 * Filename: Exclusively.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

internal actual fun <T> exclusively(monitor: Any, block: () -> T): T = synchronized(monitor, block)
