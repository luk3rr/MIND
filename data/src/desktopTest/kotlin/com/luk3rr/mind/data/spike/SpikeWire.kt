/*
 * Filename: SpikeWire.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

/** The bytes of an exchange written as JSON, one object per change: the size a message of the product would have. */
internal fun wireBytes(changes: List<Change>): Long = changes.sumOf { change ->
    val header = """{"table":"${change.table}","uid":"${change.uid}","stamp":${change.version.stamp},""" +
        """"device":"${change.version.device}","base":${change.base.stamp},"row":}"""
    val row = change.values?.let(::encode) ?: "null"
    (header.encodeToByteArray().size + row.encodeToByteArray().size).toLong()
}
