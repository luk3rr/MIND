/*
 * Filename: NsdDiscoveryTest.kt
 * Created on: December 9, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.test.platform.app.InstrumentationRegistry
import com.luk3rr.mind.core.sync.DiscoveredPeer
import com.luk3rr.mind.core.sync.Discovery
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test
import kotlin.test.assertNotNull

private const val WAIT_MS = 20_000L

/** The network service discovery of the system, between two announcers on the same device. */
class NsdDiscoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun searchingAgainReportsADeviceThatWasAlreadyThere() = runBlocking {
        val other = NsdDiscovery(context)
        val mine = NsdDiscovery(context)
        try {
            other.announce(41_001, "device-other", "Other")
            assertNotNull(mine.firstSighting { mine.announce(41_002, "device-mine", "Mine") }, "not found at first")
            assertNotNull(mine.firstSighting { mine.search() }, "not found when searched again")
        } finally {
            mine.stopAnnounce()
            other.stopAnnounce()
        }
        Unit
    }

    private suspend fun Discovery.firstSighting(ask: () -> Unit): DiscoveredPeer? = kotlinx.coroutines.coroutineScope {
        val seen = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeoutOrNull(WAIT_MS) { find().first { it.deviceId == "device-other" } }
        }
        ask()
        seen.await()
    }
}
