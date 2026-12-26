/*
 * Filename: SyncScreenshots.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.sync.LastExchange
import com.luk3rr.mind.core.sync.NearbyView
import com.luk3rr.mind.core.sync.PeerAddress
import com.luk3rr.mind.core.sync.SyncProblem
import com.luk3rr.mind.core.sync.Unreachable
import com.luk3rr.mind.core.sync.unreachableText
import com.luk3rr.mind.ui.app.DispositivosScreen
import com.luk3rr.mind.ui.app.HistoryScreen
import com.luk3rr.mind.ui.app.LostScreen
import com.luk3rr.mind.ui.app.PairScreen
import com.luk3rr.mind.ui.app.SyncModel
import com.luk3rr.mind.ui.theme.MindTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

private const val NARROW = 380

/**
 * Pictures of the screens of synchronization for the visual approval. They are written only when the environment
 * variable `MIND_SCREENSHOTS` names a folder; a normal test run does nothing here.
 */
// One picture of the screens per test, as the other files of screenshots do.
@Suppress("TooManyFunctions")
@OptIn(ExperimentalTestApi::class)
class SyncScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun androidx.compose.ui.test.ComposeUiTest.shoot(name: String) {
        val target = folder ?: return
        target.mkdirs()
        // A dialog is a root of its own, drawn over the screen: the last root is what is on top.
        ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
    }

    private fun androidx.compose.ui.test.ComposeUiTest.screen(
        dark: Boolean,
        width: Int,
        content: @Composable () -> Unit,
    ) {
        setContent {
            MindTheme(darkTheme = dark) {
                Surface(Modifier.width(width.dp).height(900.dp), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().padding(24.dp)) { content() }
                }
            }
        }
    }

    private fun both(
        name: String,
        content: @Composable (SyncModel) -> Unit,
        status: com.luk3rr.mind.core.sync.SyncStatus,
        prepare: suspend (SyncModel) -> Unit = {
        },
        after: androidx.compose.ui.test.ComposeUiTest.() -> Unit = {},
    ) {
        for ((suffix, dark, width) in listOf(
            Triple("desktop-escuro", true, 1000),
            Triple("tablet-claro", false, 800),
            Triple("estreita", true, NARROW),
        )) {
            runComposeUiTest {
                val model = SyncModel(ScriptedSync(status))
                kotlinx.coroutines.runBlocking { prepare(model) }
                screen(dark, width) { content(model) }
                waitForIdle()
                after()
                shoot("$name-$suffix")
            }
        }
    }

    @Test
    fun devicesOff() = both("sync-1-desligada", {
        DispositivosScreen(it, { 0 })
    }, status(enabled = false, devices = emptyList()))

    @Test
    fun devicesPaired() = both(
        "sync-2-dispositivos",
        { DispositivosScreen(it, { 0 }) },
        status(
            devices = listOf(
                device(),
                device(online = false).copy(deviceId = "notebook", name = "Notebook"),
            ),
        ),
    )

    @Test
    fun devicesLive() = both(
        "sync-11-ao-vivo",
        { DispositivosScreen(it, { 0 }) },
        status().copy(live = com.luk3rr.mind.core.sync.LiveState.LIVE),
    )

    @Test
    fun devicesPausedLive() = both(
        "sync-12-pausada",
        { DispositivosScreen(it, { 0 }) },
        status().copy(live = com.luk3rr.mind.core.sync.LiveState.PAUSED),
    )

    @Test
    fun devicesFailingLive() = both(
        "sync-13-com-falha",
        { DispositivosScreen(it, { 0 }) },
        status(
            devices = listOf(
                device(
                    problem = SyncProblem("Os relógios dos dois aparelhos diferem em mais de 5 minutos.", NOW),
                ),
            ),
        ).copy(live = com.luk3rr.mind.core.sync.LiveState.FAILING),
    )

    @Test
    fun devicesNotFound() = both(
        "sync-14-nao-encontrado",
        { DispositivosScreen(it, { 0 }) },
        status(
            devices = listOf(
                device(online = false, problem = SyncProblem(unreachableText(Unreachable.NO_ANSWER), NOW))
                    .copy(address = PeerAddress("192.168.0.13", 47653)),
            ),
        ).copy(address = PeerAddress("192.168.0.2", 47653), live = com.luk3rr.mind.core.sync.LiveState.NO_PEER),
    )

    @Test
    fun lostVersions() = both(
        "sync-14-versoes-substituidas",
        { LostScreen(it, { 0 }) },
        status(),
        prepare = { model ->
            (model.api as ScriptedSync).lostNow = com.luk3rr.mind.core.sync.LostList(
                NOW,
                listOf(
                    com.luk3rr.mind.core.sync.LostVersion(
                        "k1", "s", "item", "u1", "Biologia", com.luk3rr.mind.core.sync.HistoryKind.CARD,
                        "Qual a função do complexo de Golgi?", "Notebook", NOW - 120_000, NOW, listOf("payload_json"),
                    ),
                    com.luk3rr.mind.core.sync.LostVersion(
                        "k2", "s", "topic", "u2", "Biologia", com.luk3rr.mind.core.sync.HistoryKind.TOPIC,
                        "Genética", "Tablet", NOW - 90_000_000, NOW - 86_400_000, listOf("name"),
                    ),
                ),
            )
            model.openLost(1)
        },
    )

    @Test
    fun lostVersionRestore() = both(
        "sync-16-restaurar",
        { LostScreen(it, { 0 }) },
        status(),
        prepare = { model ->
            (model.api as ScriptedSync).lostNow = com.luk3rr.mind.core.sync.LostList(
                NOW,
                listOf(
                    com.luk3rr.mind.core.sync.LostVersion(
                        "k1", "s", "item", "u1", "Biologia", com.luk3rr.mind.core.sync.HistoryKind.CARD,
                        "Qual a função do complexo de Golgi?", "Notebook", NOW - 120_000, NOW, listOf("payload_json"),
                    ),
                ),
            )
            model.openLost(1)
        },
        after = {
            onNodeWithTag("lost-k1").performClick()
            waitForIdle()
        },
    )

    @Test
    fun lostVersionsEmpty() = both("sync-15-versoes-vazio", {
        LostScreen(it, { 0 })
    }, status(), prepare = { it.openLost(1) })

    @Test
    fun devicesWithNotice() = both(
        "sync-3-aviso",
        { DispositivosScreen(it, { 0 }) },
        status(last = LastExchange("Tablet-Lucas", NOW, listOf("Biologia"))),
    )

    @Test
    fun devicesWithProblem() = both(
        "sync-6-problema",
        { DispositivosScreen(it, { 0 }) },
        status(
            devices = listOf(
                device(
                    problem = SyncProblem("Biologia: outro programa está gravando neste workspace", NOW),
                ),
            ),
        ),
    )

    @Test
    fun pairing() = both(
        "sync-4-parear",
        { PairScreen(it, null) },
        status(
            devices = emptyList(),
            nearby = listOf(NearbyView("tablet", "Tablet-Lucas", PeerAddress("192.168.0.12", 47001))),
        ),
        { it.showPairing() },
    ) {
        onNodeWithTag("pair-code").performScrollTo().performTextReplacement("K7QD-M2PX-9WTF")
        onNodeWithTag("pair-address").performScrollTo().performTextReplacement("192.168.0.10:47653")
    }

    @Test
    fun history() {
        historyShots("sync-7-historico") { ScriptedSync(status()).also { it.past = HISTORY } }
        historyShots("sync-8-historico-aberto", "history-1") { ScriptedSync(status()).also { it.past = HISTORY } }
        historyShots("sync-9-historico-falha", "history-3") { ScriptedSync(status()).also { it.past = HISTORY } }
        historyShots("sync-10-historico-vazio") { ScriptedSync(status()) }
    }

    private fun historyShots(name: String, open: String? = null, sync: () -> ScriptedSync) {
        for ((suffix, dark, width) in listOf(
            Triple("desktop-escuro", true, 1000),
            Triple("tablet-claro", false, 800),
            Triple("estreita", true, NARROW),
        )) {
            runComposeUiTest {
                val model = SyncModel(sync())
                kotlinx.coroutines.runBlocking { model.openHistory() }
                screen(dark, width) { HistoryScreen(model) { 0 } }
                waitForIdle()
                if (open != null) onNodeWithTag(open).performClick()
                waitForIdle()
                shoot("$name-$suffix")
            }
        }
    }

    private val arriving = com.luk3rr.mind.core.sync.FilesStatus(
        true,
        listOf(
            queued(2, "Capítulo 3 — membrana celular", com.luk3rr.mind.core.sync.FileStage.FETCHING, done = 18L shl 20),
            queued(4, "Lista de exercícios 2", com.luk3rr.mind.core.sync.FileStage.QUEUED, size = 2L shl 20),
            queued(5, "Revolução Francesa", com.luk3rr.mind.core.sync.FileStage.QUEUED, size = 9L shl 20),
            queued(6, "Atlas de histologia", com.luk3rr.mind.core.sync.FileStage.TOO_LARGE, size = 310L shl 20),
        ),
    )

    @Test
    fun devicesFilesArriving() = both(
        "sync-20-arquivos-baixando",
        { DispositivosScreen(it, { 0 }) },
        status().copy(live = com.luk3rr.mind.core.sync.LiveState.LIVE),
        prepare = { (it.api as ScriptedSync).queue.value = arriving },
    )

    @Test
    fun devicesFilesPaused() = both(
        "sync-21-arquivos-pausados",
        { DispositivosScreen(it, { 0 }) },
        status().copy(live = com.luk3rr.mind.core.sync.LiveState.PAUSED),
        prepare = { (it.api as ScriptedSync).queue.value = arriving.copy(active = false) },
    )

    /** The library with the column of the originals, and the notice of a material whose original has not arrived. */
    @Test
    fun libraryOriginals() {
        for ((suffix, dark, width) in listOf(
            Triple("desktop-escuro", true, 1600),
            Triple("tablet-claro", false, 1200),
        )) {
            for (dialog in listOf(false, true)) {
                androidx.compose.ui.test.v2.runDesktopComposeUiTest(width, 800) {
                    val sync = ScriptedSync(status())
                    val library = library().also { it.missing = listOf(2, 3) }
                    sync.queue.value = arriving.copy(
                        files = arriving.files.map {
                            when (it.key) {
                                "1/4" -> it.copy(key = "1/3", label = "Arquivo corrompido")
                                else -> it
                            }
                        },
                    )
                    val model = com.luk3rr.mind.ui.app.BibliotecaModel(
                        ScriptedCore(ScriptedStudy(cards(1)), library = library),
                        1,
                        com.luk3rr.mind.ui.app.LibraryOriginals(sync, 1),
                    )
                    screen(dark, width) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            com.luk3rr.mind.ui.app.LocalPdfReader provides { _: com.luk3rr.mind.ui.app.ReaderTarget ->
                            },
                        ) { com.luk3rr.mind.ui.app.BibliotecaScreen(model, canWrite = true) }
                    }
                    waitForIdle()
                    if (dialog) {
                        onNodeWithTag("open-material-2").performClick()
                        waitForIdle()
                    }
                    shoot((if (dialog) "sync-23-ler-sem-original-" else "sync-22-biblioteca-originais-") + suffix)
                }
            }
        }
    }
}
