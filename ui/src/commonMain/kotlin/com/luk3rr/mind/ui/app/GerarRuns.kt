/*
 * Filename: GerarRuns.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luk3rr.mind.core.contract.RunView

private const val DATE_AND_MINUTES = 16

/** The latest generations, each with what it made, why it made less than asked and what it cost. */
@Composable
internal fun RunsList(model: GerarModel, canWrite: Boolean, onReview: (RunView) -> Unit) {
    Text("Gerações recentes", style = MaterialTheme.typography.titleLarge)
    if (model.runs.isEmpty()) Text("Nenhuma geração ainda.", Modifier.testTag("generate-no-runs"))
    ListSearch(model.runsPosition, model.runs.size, "Buscar nas gerações", "generate-search")
    val slice = model.runSlice()
    if (slice.items.isNotEmpty()) RunsTable(slice.items, RunHandlers(model, canWrite, onReview))
    Pager(model.runsPosition, slice)
}

internal fun pagesText(from: Int?, to: Int?): String = when {
    from != null && to != null -> if (from == to) "pág. $from" else "págs. $from–$to"
    from != null -> "a partir da pág. $from"
    to != null -> "até a pág. $to"
    else -> "material inteiro"
}
