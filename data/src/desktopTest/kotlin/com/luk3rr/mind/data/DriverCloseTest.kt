/*
 * Filename: DriverCloseTest.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertTrue

private const val TURNS = 2_000

/** A database may be closed while a coroutine in the background is still reading it. */
class DriverCloseTest {
    @Test
    fun closingWaitsForTheStatementThatIsRunningAndLaterOnesFail() {
        val database = File(scratchFolder("mind-close-"), "numbers.db")
        BundledSQLiteDriver().open(database.path).use { connection ->
            connection.execSQL("PRAGMA journal_mode = WAL")
            connection.execSQL("CREATE TABLE number (value INTEGER)")
            connection.execSQL("INSERT INTO number VALUES (1)")
        }
        repeat(TURNS) {
            // Without the wait, the connection is taken from under the reader and the whole test process dies.
            val driver = writableDriver(database.path)
            val reading = CountDownLatch(1)
            var failure: Throwable? = null
            val reader = thread {
                failure = runCatching {
                    // Short statements, so that closing lands on every step of one.
                    while (true) {
                        driver.rows("SELECT value FROM number") { Columns(it).int() }
                        reading.countDown()
                    }
                }.exceptionOrNull()
            }
            reading.await()
            driver.close()
            reader.join()
            assertTrue(failure?.message.orEmpty().contains("closed"), "$failure")
        }
    }
}
