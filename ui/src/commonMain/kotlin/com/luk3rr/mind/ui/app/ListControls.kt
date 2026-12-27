/*
 * Filename: ListControls.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.listing.ListSlice
import com.luk3rr.mind.core.listing.matching
import com.luk3rr.mind.core.listing.sliceOf
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET

/** The search box shows up only when a list has at least this many items. */
private const val SEARCH_MIN = 6

/** What the person typed in the search of a list and, when it has pages of [pageSize] items, the page they are on. */
class ListPosition(private val pageSize: Int = Int.MAX_VALUE) {
    var query by mutableStateOf("")
        private set
    var page by mutableStateOf(1)
        private set

    /** A new search starts on the first page. */
    fun search(text: String) {
        query = text
        page = 1
    }

    fun go(to: Int) {
        page = to
    }

    fun reset() = search("")

    /** Everything the search finds, for a list shown without pages. */
    fun <T> matched(all: List<T>, text: (T) -> String): List<T> = matching(all, query, text)

    fun <T> slice(all: List<T>, text: (T) -> String): ListSlice<T> = sliceOf(all, query, page, pageSize, text)
}

/** The search box above a list of [total] items; hidden while the list is short. */
@Composable
internal fun ListSearch(position: ListPosition, total: Int, label: String, tag: String) {
    if (total < SEARCH_MIN && position.query.isEmpty()) return
    OutlinedTextField(
        position.query,
        position::search,
        Modifier.fillMaxWidth().testTag(tag),
        placeholder = { Text(label) },
        singleLine = true,
    )
}

/** Says that the search finds nothing. */
@Composable
internal fun NoMatches(position: ListPosition) {
    if (position.query.isEmpty()) return
    Text("Nenhum resultado para “${position.query}”.", Modifier.testTag("list-no-matches"))
}

/** "21–40 de 57" with the way to the other pages, below a list; says so when the search finds nothing. */
@Composable
internal fun <T> Pager(position: ListPosition, slice: ListSlice<T>) {
    if (slice.matched.isEmpty()) NoMatches(position)
    if (slice.pageCount <= 1) return
    PageControls(
        range = "${slice.from}–${slice.to} de ${slice.matched.size}",
        page = "Página ${slice.page} de ${slice.pageCount}",
        onPrevious = { position.go(slice.page - 1) }.takeIf { slice.page > 1 },
        onNext = { position.go(slice.page + 1) }.takeIf { slice.page < slice.pageCount },
        tag = "list",
    )
}

/**
 * The range of what is shown and the way to the other pages; a `null` way has nowhere to go. [page] says which page it
 * is, where the list knows it.
 */
@Composable
internal fun PageControls(range: String, page: String?, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, tag: String) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(range, Modifier.testTag("$tag-range"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            { onPrevious?.invoke() },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-previous"),
            enabled = onPrevious != null,
        ) { Text("Anterior") }
        page?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        OutlinedButton(
            { onNext?.invoke() },
            Modifier.heightIn(min = TOUCH_TARGET).testTag("$tag-next"),
            enabled = onNext != null,
        ) { Text("Próxima") }
    }
}
