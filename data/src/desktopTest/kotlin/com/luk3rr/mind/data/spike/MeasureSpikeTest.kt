/*
 * Filename: MeasureSpikeTest.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.spike

import androidx.sqlite.SQLiteConnection
import java.io.File
import kotlin.test.Test
import kotlin.time.measureTimedValue

private fun report(line: String) = println("MEASURE $line")

private fun <T> timed(what: String, block: () -> T): T {
    val (result, duration) = measureTimedValue(block)
    report("$what: ${duration.inWholeMilliseconds} ms")
    return result
}

private fun SQLiteConnection.compactSize(file: File): Long {
    run("VACUUM")
    return file.length()
}

/** A fingerprint of each table as it would travel: the whole contents do not fit in the memory of the tests. */
private fun SQLiteConnection.digest(): Map<String, Any?> = SYNCED.associate { table ->
    val uids = rows("SELECT uid FROM ${table.name}").map { it.getValue("uid") as String }
    table.name to (uids.size to uids.sumOf { wireRow(table, it).hashCode().toLong() })
}

/** One whole exchange from [from] to [to], with what it weighs and how long each side takes. */
private fun exchange(what: String, from: Replica, to: Replica) {
    val changes = timed("$what, collect") { to.pending(from) }
    report("$what: ${changes.size} changes, ${wireBytes(changes)} bytes of JSON")
    timed("$what, merge") { to.pull(from) }
}

class MeasureSpikeTest {
    @Test
    fun measureALargeWorkspace() {
        val file = largeWorkspace()
        report("rows: $CHUNKS chunks, $ITEMS items, $REVIEWS reviews, $ATTEMPTS attempts, $RUNS runs")
        openDatabase(file).use { db ->
            report("size before conversion: ${db.compactSize(file)} bytes")
            timed("conversion") { db.convertForSync(KEY) }
            report("size after conversion: ${db.compactSize(file)} bytes")
        }
        Replica("pc", file).use { pc ->
            Replica("tablet", file).use { tablet ->
                exchange("nothing new", pc, tablet)
                timed("study on one device, with the triggers") { pc.db.evening() }
                exchange("an evening of study", pc, tablet)
                exchange("the echo of it", tablet, pc)
                pc.db.importMaterial()
                exchange("a new material", pc, tablet)
                exchange("the echo of it", tablet, pc)
                pc.db.run("DELETE FROM material WHERE id = 101")
                exchange("a deleted material", pc, tablet)
                exchange("nothing new after all that", pc, tablet)
                settle(pc, tablet)
                timed("comparing every row of both") { assertSame(pc.db.digest(), tablet.db.digest(), "large") }
            }
        }
        file.parentFile.deleteRecursively()
    }
}
