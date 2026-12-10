/*
 * Filename: SyncAndroidTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import androidx.test.platform.app.InstrumentationRegistry
import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.ChangesRequest
import com.luk3rr.mind.core.sync.Deletions
import com.luk3rr.mind.core.sync.ExchangeResult
import com.luk3rr.mind.core.sync.Hello
import com.luk3rr.mind.core.sync.PROOF_CLIENT
import com.luk3rr.mind.core.sync.PROOF_SERVER
import com.luk3rr.mind.core.sync.PairReply
import com.luk3rr.mind.core.sync.PairRequest
import com.luk3rr.mind.core.sync.PairingWindow
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PullRequest
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SnapshotRequest
import com.luk3rr.mind.core.sync.SyncHandlers
import com.luk3rr.mind.core.sync.WorkspaceEntry
import com.luk3rr.mind.core.sync.sameText
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

private const val SECRET = "K7QDM2PX9WTF"
private const val NOW = 1_773_154_800_000L

/** Hello and pairing for a device that has nothing else to offer. */
private class Handlers(private val self: DeviceIdentity) : SyncHandlers {
    val window = PairingWindow({ NOW }, { SECRET })
    val paired = mutableMapOf<String, String>()

    override suspend fun pair(request: PairRequest, remoteHost: String): PairReply {
        val secret = window.accept { given ->
            sameText(
                request.proof,
                HmacPairingProofs.proof(given, self.fingerprint, request.certFingerprint, PROOF_CLIENT),
            )
        } ?: error("refused")
        paired[request.certFingerprint] = request.deviceId
        return PairReply(
            self.deviceId,
            self.name,
            HmacPairingProofs.proof(secret, self.fingerprint, request.certFingerprint, PROOF_SERVER),
        )
    }

    override suspend fun contacted(caller: String, remoteHost: String, exchange: Boolean) = Unit

    override suspend fun hello(caller: String) = Hello(1, self.deviceId, self.name, "device-test")

    override suspend fun workspaces(caller: String) = emptyList<WorkspaceEntry>()

    override suspend fun deletions(caller: String, theirs: Deletions) = Deletions()

    override suspend fun createSnapshot(caller: String, syncId: String, request: SnapshotRequest): SnapshotManifest =
        error("not here")

    override suspend fun changes(caller: String, syncId: String, request: ChangesRequest): ChangeBatch =
        error("not here")

    override suspend fun result(caller: String, syncId: String, result: ExchangeResult) = Unit

    override suspend fun download(caller: String, snapshotId: String, sink: ByteSink) = Unit

    override suspend fun file(caller: String, syncId: String, hash: String, sink: ByteSink, from: Long) = Unit

    override suspend fun pullRequested(caller: String, syncId: String, request: PullRequest, remoteHost: String) = Unit
}

private fun identity(name: String): DeviceIdentity {
    val dir =
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "sync-$name-${System.nanoTime()}")
    var n = 0
    return DeviceIdentity.loadOrCreate(dir.path, name, IdSource { "device-$name-${++n}" }) { NOW }
}

/** What only a real Android runtime can tell: certificates, TLS 1.3 with pinned fingerprints, the local address. */
class SyncAndroidTest {
    @Test
    fun anIdentityIsMadeWithTheCertificatesOfAndroid() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "sync-identity")
        dir.deleteRecursively()
        val first = DeviceIdentity.loadOrCreate(dir.path, "Tablet", IdSource { "tablet-1" }) { NOW }
        val again = DeviceIdentity.loadOrCreate(dir.path, "Tablet", IdSource { "tablet-2" }) { NOW }
        assertEquals("tablet-1", again.deviceId)
        assertEquals(first.fingerprint, again.fingerprint)
        assertEquals(64, first.fingerprint.length)
    }

    @Test
    fun twoDevicesPairAndTalkOverPinnedTls13() {
        runBlocking { pairAndTalk() }
    }

    private suspend fun pairAndTalk() {
        val a = identity("a")
        val b = identity("b")
        val handlers = Handlers(a)
        val server = TlsSyncServer(a, { handlers.paired[it] }, { android.util.Log.e("MINDSYNC", it) })
        val port = server.start(handlers)
        try {
            handlers.window.open()
            val pinned = TlsPeerClient(b, PeerAddress("127.0.0.1", port), a.fingerprint)
            val reply = pinned.pair { serverFingerprint ->
                PairRequest(
                    HmacPairingProofs.proof(SECRET, serverFingerprint, b.fingerprint, PROOF_CLIENT),
                    b.deviceId,
                    b.name,
                    b.fingerprint,
                )
            }
            assertEquals(a.deviceId, reply.deviceId)
            assertEquals(a.deviceId, pinned.hello().deviceId)
            assertEquals("TLSv1.3", pinned.lastProtocol)
            val stranger = TlsPeerClient(b, PeerAddress("127.0.0.1", port), identity("c").fingerprint)
            val refused = runCatching { stranger.hello() }
            assertNotNull(refused.exceptionOrNull())
        } finally {
            server.stop()
        }
    }

    @Test
    fun theLocalAddressCanBeAskedFor() {
        val host = localNetworkHost()
        assertEquals(true, host == null || host.count { it == '.' } == 3)
    }
}
