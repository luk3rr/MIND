/*
 * Filename: SyncIndicatorState.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.sync.FileStage
import com.luk3rr.mind.core.sync.FilesStatus
import com.luk3rr.mind.core.sync.HistoryEntry
import com.luk3rr.mind.core.sync.HistoryResult
import com.luk3rr.mind.core.sync.LiveState
import com.luk3rr.mind.core.sync.SyncStatus

private const val PERCENT = 100

/** What the status bar needs of synchronization. */
internal class SyncBar(val model: SyncModel, val tzOffset: TzOffset, val openSettings: () -> Unit)

/** The bar's way into synchronization, where the app has it: its panel leads to the screen of the devices. */
internal fun syncBarOf(model: SyncModel?, tzOffset: TzOffset, choose: (Section) -> Unit): SyncBar? = model?.let {
    SyncBar(it, tzOffset) {
        it.back()
        choose(Section.DISPOSITIVOS)
    }
}

/** What synchronization says in the status bar: [label] in the tip of its icon, [title] at the head of its panel. */
internal enum class SyncIndicator(val label: String, val title: String) {
    OFF("desligada", "Sincronização desligada"),
    NOT_PAIRED("sem aparelho pareado", "Nenhum aparelho pareado"),
    SEARCHING("procurando aparelho", "Procurando aparelho"),
    UP_TO_DATE("em dia", "Em dia"),
    SYNCING("sincronizando", "Sincronizando…"),
    DONE("concluída", "Sincronizado agora"),
    ATTENTION("precisa de atenção", "Precisa de atenção"),
    PAUSED("pausada", "Sincronização pausada"),
}

/**
 * The state of the icon, the first that applies. [justSynced] is set for a moment after an exchange that worked.
 * Data moving comes before the pause, since "Sincronizar agora" exchanges while paused.
 */
internal fun syncIndicator(status: SyncStatus, files: FilesStatus, justSynced: Boolean): SyncIndicator = when {
    !status.enabled -> SyncIndicator.OFF
    status.devices.isEmpty() -> SyncIndicator.NOT_PAIRED
    status.exchanging || (files.active && files.current != null) -> SyncIndicator.SYNCING
    status.live == LiveState.PAUSED -> SyncIndicator.PAUSED
    needsAttention(status, files) -> SyncIndicator.ATTENTION
    justSynced -> SyncIndicator.DONE
    status.live == LiveState.NO_PEER -> SyncIndicator.SEARCHING
    else -> SyncIndicator.UP_TO_DATE
}

private fun needsAttention(status: SyncStatus, files: FilesStatus) = status.live == LiveState.FAILING ||
    status.devices.any { it.problem != null } ||
    files.files.any { it.stage == FileStage.FAILED || it.stage == FileStage.NO_SPACE }

/** The pending originals in a few lines: what arrives now, how many wait and how many cannot come by themselves. */
internal fun fileLines(files: FilesStatus): List<String> {
    val current = files.current
    val queued = files.files.count { it.stage == FileStage.QUEUED }
    val large = files.files.count { it.stage == FileStage.TOO_LARGE }
    val noSpace = files.files.count { it.stage == FileStage.NO_SPACE }
    val noDevice = files.files.count { it.stage == FileStage.WAITING || it.stage == FileStage.FAILED }
    return listOfNotNull(
        current?.let {
            val percent = if (it.size > 0) it.done * PERCENT / it.size else 0
            "Baixando ${it.label}, $percent%"
        },
        countText(queued, "arquivo na fila", "arquivos na fila").takeIf { queued > 0 },
        countText(large, "arquivo acima de 200 MB", "arquivos acima de 200 MB").takeIf { large > 0 },
        countText(noSpace, "arquivo esperando espaço", "arquivos esperando espaço").takeIf { noSpace > 0 },
        countText(noDevice, "arquivo esperando outro aparelho", "arquivos esperando outro aparelho")
            .takeIf { noDevice > 0 },
    )
}

/** One exchange of the history in a sentence; [withDevice] names the device when there is more than one. */
internal fun updateLine(entry: HistoryEntry, withDevice: Boolean): String {
    val who = if (withDevice) " (${entry.deviceName})" else ""
    if (entry.result == HistoryResult.FAILED) return "✕ Troca falhou$who"
    return "${directionText(entry.direction)}$who: ${itemsText(entry)}"
}
