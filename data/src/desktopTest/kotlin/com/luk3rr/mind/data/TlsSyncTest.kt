/*
 * Filename: TlsSyncTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("TooManyFunctions")

package com.luk3rr.mind.data

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.sync.ByteSink
import com.luk3rr.mind.core.sync.ChangeBatch
import com.luk3rr.mind.core.sync.ChangesRequest
import com.luk3rr.mind.core.sync.Deletions
import com.luk3rr.mind.core.sync.ExchangeResult
import com.luk3rr.mind.core.sync.Hello
import com.luk3rr.mind.core.sync.LogHead
import com.luk3rr.mind.core.sync.PROOF_CLIENT
import com.luk3rr.mind.core.sync.PROOF_SERVER
import com.luk3rr.mind.core.sync.PairReply
import com.luk3rr.mind.core.sync.PairRequest
import com.luk3rr.mind.core.sync.PairingWindow
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.PeerUnreachableException
import com.luk3rr.mind.core.sync.PullRequest
import com.luk3rr.mind.core.sync.SYNC_PROTOCOL
import com.luk3rr.mind.core.sync.SnapshotManifest
import com.luk3rr.mind.core.sync.SnapshotRequest
import com.luk3rr.mind.core.sync.SyncErrorCode
import com.luk3rr.mind.core.sync.SyncException
import com.luk3rr.mind.core.sync.SyncHandlers
import com.luk3rr.mind.core.sync.WorkspaceEntry
import com.luk3rr.mind.core.sync.sameText
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.ConnectException
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L
private const val SECRET = "K7QDM2PX9WTF"
private const val BIG = 3 * 1024 * 1024
private const val TURNS_OFF = 500

private fun identity(name: String): DeviceIdentity {
    var n = 0
    val dir = scratchFolder("mind-identity-")
    return DeviceIdentity.loadOrCreate(dir.path, name, IdSource { "device-$name-${++n}" }) { NOW }
}

/** The handlers of a device that pairs with whoever knows the secret. */
private class FakeHandlers(private val self: DeviceIdentity) : SyncHandlers {
    val window = PairingWindow({ NOW }, { SECRET })
    val paired = mutableMapOf<String, String>()
    val calls = CopyOnWriteArrayList<String>()

    override suspend fun pair(request: PairRequest, remoteHost: String): PairReply {
        calls += "pair"
        val secret = window.accept { given ->
            sameText(
                request.proof,
                HmacPairingProofs.proof(given, self.fingerprint, request.certFingerprint, PROOF_CLIENT),
            )
        } ?: throw SyncException(SyncErrorCode.PAIR_REFUSED, "No.")
        paired[request.certFingerprint] = request.deviceId
        return PairReply(
            self.deviceId,
            self.name,
            HmacPairingProofs.proof(secret, self.fingerprint, request.certFingerprint, PROOF_SERVER),
        )
    }

    override suspend fun contacted(caller: String, remoteHost: String, exchange: Boolean) = Unit

    override suspend fun hello(caller: String): Hello {
        calls += "hello:$caller"
        return Hello(SYNC_PROTOCOL, self.deviceId, self.name, "test", NOW)
    }

    override suspend fun workspaces(caller: String) =
        listOf(WorkspaceEntry("w", "Study", "0012", LogHead("log", "writer", 3)))

    override suspend fun deletions(caller: String, theirs: Deletions): Deletions {
        calls += "deletions:$caller:${theirs.deleted}"
        return Deletions(mapOf("gone-here" to 7L))
    }

    override suspend fun changes(caller: String, syncId: String, request: ChangesRequest) =
        ChangeBatch("log", request.since, (request.since ?: 0) + 1, emptyList())

    override suspend fun result(caller: String, syncId: String, result: ExchangeResult) {
        calls += "result:$caller:$syncId:${result.upTo}:${result.applied}"
    }

    override suspend fun createSnapshot(caller: String, syncId: String, request: SnapshotRequest): SnapshotManifest =
        throw SyncException(SyncErrorCode.SYNC_OFF, "off")

    override suspend fun download(caller: String, snapshotId: String, sink: ByteSink) {
        if (snapshotId == "gone") throw SyncException(SyncErrorCode.SNAPSHOT_GONE, "gone")
        val chunk = ByteArray(BIG / 3) { 7 }
        repeat(3) { sink.write(chunk, 0, chunk.size) }
    }

    override suspend fun file(caller: String, syncId: String, hash: String, sink: ByteSink, from: Long) = Unit

    override suspend fun pullRequested(caller: String, syncId: String, request: PullRequest, remoteHost: String) {
        calls += "pull:$caller:$syncId:${request.port}:$remoteHost"
    }
}

private fun test(block: suspend () -> Unit) = runBlocking { block() }

private class Counter : ByteSink {
    var bytes = 0L

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        this.bytes += length
    }
}

private class Pair(val log: MutableList<String> = CopyOnWriteArrayList()) {
    val a = identity("a")
    val b = identity("b")
    val handlers = FakeHandlers(a)
    val server = TlsSyncServer(a, { handlers.paired[it] }, { log += it })
    var port = 0

    suspend fun start(): Pair = also { port = server.start(handlers) }

    fun client(expected: String = a.fingerprint, who: DeviceIdentity = b) =
        TlsPeerClient(who, PeerAddress("127.0.0.1", port), expected)

    /** The request of [b] for a server whose certificate has [serverFingerprint], proving it knows [secret]. */
    fun request(secret: String, serverFingerprint: String, asFingerprint: String = b.fingerprint) = PairRequest(
        HmacPairingProofs.proof(secret, serverFingerprint, b.fingerprint, PROOF_CLIENT),
        b.deviceId,
        b.name,
        asFingerprint,
    )
}

class TlsSyncTest {
    // A port that closes late shows in a few of every thousand tries, so it is turned on and off many times.
    @Test
    fun thePortIsClosedAsSoonAsTheServerHasStopped() = test {
        val pair = Pair()
        repeat(TURNS_OFF) {
            pair.start()
            pair.server.stop()
            assertFailsWith<ConnectException> { Socket("127.0.0.1", pair.port).close() }
        }
    }

    @Test
    fun theIdentityIsMadeOnceAndKept() {
        val dir = scratchFolder("mind-identity-")
        val first = DeviceIdentity.loadOrCreate(dir.path, "PC", IdSource { "id-1" }) { NOW }
        val again = DeviceIdentity.loadOrCreate(dir.path, "PC", IdSource { "id-2" }) { NOW }
        assertEquals("id-1", first.deviceId)
        assertEquals(first.deviceId, again.deviceId)
        assertEquals(first.fingerprint, again.fingerprint)
        assertEquals(64, first.fingerprint.length)
        assertNotEquals(first.fingerprint, identity("other").fingerprint)
        assertFalse(File(dir, "sync/identity.key").canRead().not())
    }

    @Test
    fun aStrangerCanPairOnceWithTheSecretAndThenTalks() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val stranger = assertFailsWith<SyncException> { pair.client().hello() }
        assertEquals(SyncErrorCode.NOT_PAIRED, stranger.code)
        val reply = pair.client().pair { pair.request(SECRET, it) }
        assertEquals(pair.a.deviceId, reply.deviceId)
        assertEquals(pair.a.deviceId, pair.client().hello().deviceId)
        assertTrue("hello:${pair.b.deviceId}" in pair.handlers.calls)
        val again = assertFailsWith<SyncException> {
            pair.client().pair { pair.request(SECRET, it) }
        }
        assertEquals(SyncErrorCode.PAIR_REFUSED, again.code)
        pair.server.stop()
    }

    @Test
    fun aDeviceWithoutAPinnedFingerprintCanOnlyPairAndLearnsTheFingerprint() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val open = TlsPeerClient(pair.b, PeerAddress("127.0.0.1", pair.port), null)
        var seen = ""
        val reply = open.pair { fingerprint ->
            seen = fingerprint
            pair.request(SECRET, fingerprint)
        }
        assertEquals(pair.a.fingerprint, seen)
        assertEquals(HmacPairingProofs.proof(SECRET, pair.a.fingerprint, pair.b.fingerprint, PROOF_SERVER), reply.proof)
        assertFailsWith<IllegalStateException> { open.hello() }
        pair.server.stop()
    }

    @Test
    fun aWrongSecretIsRefused() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val error = assertFailsWith<SyncException> {
            pair.client().pair { pair.request("WRONGWRONG12", it) }
        }
        assertEquals(SyncErrorCode.PAIR_REFUSED, error.code)
        assertTrue(pair.handlers.paired.isEmpty())
        pair.server.stop()
    }

    @Test
    fun aRequestThatNamesAnotherCertificateIsRefusedBeforeTheSecretIsLooked() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val error = assertFailsWith<SyncException> {
            pair.client().pair { pair.request(SECRET, it, asFingerprint = pair.a.fingerprint) }
        }
        assertEquals(SyncErrorCode.PAIR_REFUSED, error.code)
        assertTrue("pair" !in pair.handlers.calls)
        pair.server.stop()
    }

    @Test
    fun theDeletionsGoBothWaysOverTheChannel() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        pair.client().pair { pair.request(SECRET, it) }
        val theirs = pair.client().deletions(Deletions(mapOf("gone-there" to 5L)))
        assertEquals(mapOf("gone-here" to 7L), theirs.deleted)
        assertTrue("deletions:${pair.b.deviceId}:{gone-there=5}" in pair.handlers.calls)
        pair.server.stop()
    }

    @Test
    fun aForgottenDeviceIsRefusedAgain() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        pair.client().pair { pair.request(SECRET, it) }
        pair.handlers.paired.clear()
        val error = assertFailsWith<SyncException> { pair.client().workspaces() }
        assertEquals(SyncErrorCode.NOT_PAIRED, error.code)
        pair.server.stop()
    }

    @Test
    fun aClientDoesNotTalkToACertificateItDidNotPin() = test {
        val pair = Pair().start()
        val impostor = identity("impostor")
        assertFailsWith<PeerUnreachableException> { pair.client(expected = impostor.fingerprint).hello() }
        assertTrue(pair.handlers.calls.isEmpty())
        pair.server.stop()
    }

    @Test
    fun theChannelSpeaksTls13() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val client = pair.client()
        client.pair { pair.request(SECRET, it) }
        assertEquals("TLSv1.3", client.lastProtocol)
        pair.server.stop()
    }

    @Test
    fun aLargeDownloadStreamsAndAnErrorBeforeItStillArrivesAsAnError() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val client = pair.client()
        client.pair { pair.request(SECRET, it) }
        val counter = Counter()
        client.download("snapshot", counter)
        assertEquals(BIG.toLong(), counter.bytes)
        val gone = assertFailsWith<SyncException> { client.download("gone", Counter()) }
        assertEquals(SyncErrorCode.SNAPSHOT_GONE, gone.code)
        val refused = assertFailsWith<SyncException> { client.createSnapshot("w", SnapshotRequest(NOW)) }
        assertEquals(SyncErrorCode.SYNC_OFF, refused.code)
        assertEquals(8, client.changes("w", ChangesRequest(LogHead("mine", "b", 1), 7, NOW)).upTo)
        client.result("w", ExchangeResult("mine", 8, applied = true))
        assertTrue("result:${pair.b.deviceId}:w:8:true" in pair.handlers.calls)
        client.requestPull("w", 4321)
        assertTrue("pull:${pair.b.deviceId}:w:4321:127.0.0.1" in pair.handlers.calls)
        pair.server.stop()
    }

    @Test
    fun theServerKeepsItsPreferredPortBetweenRunsAndFallsBackWhenItIsBusy() = test {
        val free = java.net.ServerSocket(0).use { it.localPort }
        val identity = identity("a")
        val handlers = FakeHandlers(identity)
        val first = TlsSyncServer(identity, { null }, preferredPort = free)
        assertEquals(free, first.start(handlers))
        first.stop()
        val again = TlsSyncServer(identity, { null }, preferredPort = free)
        assertEquals(free, again.start(handlers))
        val busy = TlsSyncServer(identity, { null }, preferredPort = free)
        assertNotEquals(free, busy.start(handlers))
        again.stop()
        busy.stop()
    }

    @Test
    fun noPortIsOpenAfterStop() = test {
        val pair = Pair().start()
        Socket("127.0.0.1", pair.port).close()
        pair.server.stop()
        // the kernel may take a moment to drop the listener that was closed while a thread waited in accept
        repeat(20) { if (runCatching { Socket("127.0.0.1", pair.port).close() }.isSuccess) Thread.sleep(50) }
        assertFailsWith<ConnectException> { Socket("127.0.0.1", pair.port) }
    }

    @Test
    fun theLogNeverHoldsASecretOrAFingerprint() = test {
        val pair = Pair().start()
        pair.handlers.window.open()
        val client = pair.client()
        client.pair { pair.request(SECRET, it) }
        client.hello()
        runCatching { pair.client(expected = pair.b.fingerprint).hello() }
        pair.server.stop()
        val text = pair.log.joinToString("\n")
        assertTrue(text.isNotEmpty())
        assertFalse(SECRET in text)
        assertFalse(Regex("[0-9a-f]{64}").containsMatchIn(text))
    }
}
