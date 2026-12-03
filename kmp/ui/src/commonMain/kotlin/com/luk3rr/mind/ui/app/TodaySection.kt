/*
 * Filename: TodaySection.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.Composable

/** Today, with the stopwatch and the ways into the other sections. */
@Composable
internal fun TodaySection(
    onSection: (Section) -> Unit,
    models: ShellModels,
    canWrite: Boolean,
    tzOffset: (Long) -> Int,
) {
    val actions = TodayActions(
        openLibrary = { onSection(Section.BIBLIOTECA) },
        practice = { onSection(Section.PRATICAR) },
        train = {
            models.gerar.train(it)
            onSection(Section.GERAR)
        },
        canWrite = canWrite,
    )
    HojeScreen(
        models.today,
        onStudy = { onSection(Section.ESTUDAR) },
        onPending = {
            models.openPending()
            onSection(Section.PRATICAR)
        },
        sync = models.sync,
        tzOffset = tzOffset,
        onSync = { onSection(Section.DISPOSITIVOS) },
        actions = actions,
        timer = { TimerCard(models.time, models.nowMs, canWrite) },
    )
}
