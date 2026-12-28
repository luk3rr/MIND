/*
 * Filename: ReaderWindows.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import kotlinx.coroutines.launch

/**
 * Puts [content] in a window of its own, where the platform has windows: [raise] changes each time the window is asked
 * to come to the front, and [onClose] is called when the person closes it.
 */
fun interface ReaderWindowHost {
    @Composable
    fun Open(title: String, raise: Int, onClose: () -> Unit, content: @Composable () -> Unit)
}

val LocalReaderWindows = staticCompositionLocalOf<ReaderWindowHost?> { null }

/** Opens a PDF in a window of its own; `null` where there are no other windows or no reader. */
val LocalPdfWindow = staticCompositionLocalOf<((ReaderTarget) -> Unit)?> { null }

/** One material open in a window of its own. */
class DetachedReader(
    private val core: CoreApi,
    val workspaceId: Int,
    target: ReaderTarget,
    private val reading: ReadingMode,
    private val placed: (materialId: Int, page: Int) -> Unit = { _, _ -> },
) {
    val materialId = target.materialId
    var model by mutableStateOf(modelAt(target))
        private set
    val novo = NovoItemModel(core, workspaceId)

    /** Counts the times the window was asked to come to the front. */
    var raised by mutableStateOf(0)
        private set

    /** Whether this window has the focus: reading in it is using the app. */
    var focused by mutableStateOf(false)

    /** Brings the window forward, going to the page when one is asked for. */
    fun show(target: ReaderTarget) {
        if (target.page != null) {
            novo.close()
            model = modelAt(target)
        }
        raised += 1
    }

    private fun modelAt(target: ReaderTarget): ReaderModel {
        val source = MaterialSource(core, workspaceId, materialId) { placed(materialId, it) }
        return ReaderModel(core, workspaceId, target, reading, source)
    }
}

/** The windows of the reader that are open: at most one for each material. */
class ReaderWindows(
    private val core: CoreApi,
    private val workspaceId: Int,
    private val reading: ReadingMode = ReadingMode(),
    private val placed: (materialId: Int, page: Int) -> Unit = { _, _ -> },
) {
    val open = mutableStateListOf<DetachedReader>()

    val anyFocused get() = open.any { it.focused }

    fun has(materialId: Int) = find(workspaceId, materialId) != null

    /**
     * Opens a material, of this workspace or of [from], which the core must have open. [visit] is a page to look at
     * without it counting as where the person stopped.
     */
    fun show(target: ReaderTarget, from: Int = workspaceId, visit: Int? = null) {
        val here: (Int, Int) -> Unit = if (from == workspaceId) placed else { _, _ -> }
        val reader = find(from, target.materialId)?.also { it.show(target) }
            ?: DetachedReader(core, from, target, reading, here).also { open.add(it) }
        visit?.let { reader.model.visit(it) }
    }

    private fun find(from: Int, materialId: Int) =
        open.firstOrNull { it.workspaceId == from && it.materialId == materialId }

    fun close(reader: DetachedReader) {
        open.remove(reader)
    }
}

@Composable
private fun Watched(reader: DetachedReader) {
    val window = LocalWindowInfo.current
    LaunchedEffect(window, reader) { snapshotFlow { window.isWindowFocused }.collect { reader.focused = it } }
    DisposableEffect(reader) { onDispose { reader.focused = false } }
}

/** The windows of the reader, which stay open while the person moves between the sections of the app. */
@Composable
internal fun DetachedReaders(windows: ReaderWindows, pictures: PictureLoader, canWrite: Boolean, hints: Boolean) {
    val host = LocalReaderWindows.current ?: return
    windows.open.forEach { reader ->
        key(reader.workspaceId, reader.materialId) {
            val view = remember { ReadingView() }
            val title = reader.model.info?.title ?: "MIND · Leitor"
            host.Open(title, reader.raised, { windows.close(reader) }) {
                Watched(reader)
                ImmersiveScreen(view.focus)
                CompositionLocalProvider(
                    LocalPictures provides pictures,
                    LocalPdfReader provides null,
                    LocalPdfActions provides null,
                ) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        key(reader.model) {
                            val padding = if (view.reading) 0.dp else 16.dp
                            ReaderScreen(reader.model, reader.novo, canWrite, hints, Modifier.padding(padding), view)
                        }
                    }
                }
            }
        }
    }
}

/** What the screens inside need to show pictures and to open PDFs, here or in a window of their own. */
@Composable
internal fun ReaderEntries(
    pictures: PictureLoader,
    models: ShellModels,
    section: Section,
    onSection: (Section) -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val chunks: (ChunkTarget) -> Unit = { target ->
        scope.launch {
            models.biblioteca.openSource(target)
            onSection(Section.BIBLIOTECA)
        }
    }
    // Which originals are here changes with synchronization, so it is asked again on each section.
    LaunchedEffect(models, section) { models.biblioteca.loadMissing() }
    val here: ((ReaderTarget) -> Unit)? = remember(models) { models::openReader.takeIf { models.readsPdf } }
    val apart: ((ReaderTarget) -> Unit)? =
        if (LocalReaderWindows.current != null && models.readsPdf) {
            { models.windows.show(it) }
        } else {
            null
        }
    CompositionLocalProvider(
        LocalPictures provides pictures,
        LocalItemAssist provides models.itemAssist,
        LocalTopicSource provides models.topicSource,
        LocalPdfReader provides here,
        LocalPdfWindow provides apart,
        LocalChunkViewer provides chunks,
        LocalMissingOriginals provides models.biblioteca.missing,
        content = content,
    )
}
