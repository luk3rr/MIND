/*
 * Filename: DateField.kt
 * Created on: December 4, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.planning.CalendarMonth
import com.luk3rr.mind.core.planning.DueDates
import com.luk3rr.mind.ui.app.SystemBack
import com.luk3rr.mind.ui.theme.LocalPalette
import com.luk3rr.mind.ui.theme.Space

private const val WEEK = 7
private val WEEKDAYS = listOf("D", "S", "T", "Q", "Q", "S", "S")
private val CALENDAR_WIDTH = 336.dp

/** What a calendar shows and does: the day chosen and today, both as `yyyy-mm-dd`. */
private class Days(val tag: String, val chosen: String, val today: String, val pick: (String) -> Unit)

/**
 * A date that is chosen in a calendar, never typed: [value] is `yyyy-mm-dd`, or empty for none. The calendar opens
 * under the field, on the month of the date or of [today].
 */
@Composable
fun DateField(tag: String, label: String, value: String, today: String, onChange: (String) -> Unit) {
    var shown: CalendarMonth? by remember { mutableStateOf(null) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            OutlinedButton(
                { shown = if (shown == null) CalendarMonth.of(value.ifEmpty { today }) else null },
                Modifier.testTag(tag),
            ) { Text((if (value.isEmpty()) "Escolher data" else DueDates.written(value)) + " ▾") }
            if (value.isNotEmpty()) {
                TextButton(
                    {
                        onChange("")
                        shown = null
                    },
                    Modifier.testTag("$tag-clear"),
                ) { Text("Sem data") }
            }
        }
        SystemBack(enabled = shown != null) { shown = null }
        shown?.let { month ->
            val days = Days(tag, value, today) {
                onChange(it)
                shown = null
            }
            Calendar(month, days) { shown = it }
        }
    }
}

@Composable
private fun Calendar(month: CalendarMonth, days: Days, show: (CalendarMonth) -> Unit) {
    // Inside a dialog that scrolls, a calendar that opens below the fold is brought into sight.
    val sight = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { sight.bringIntoView() }
    Card(Modifier.widthIn(max = CALENDAR_WIDTH).bringIntoViewRequester(sight).testTag("${days.tag}-calendar")) {
        Column(Modifier.padding(Space.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ show(month.previous()) }, Modifier.testTag("${days.tag}-previous")) { Text("‹") }
                Text(
                    month.title,
                    Modifier.weight(1f).testTag("${days.tag}-month"),
                    textAlign = TextAlign.Center,
                )
                TextButton({ show(month.next()) }, Modifier.testTag("${days.tag}-next")) { Text("›") }
            }
            Row {
                WEEKDAYS.forEach {
                    Text(
                        it,
                        Modifier.weight(1f),
                        color = LocalPalette.current.muted,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val cells: List<Int?> = List(month.leading) { null } + (1..month.days)
            cells.chunked(WEEK).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        if (day == null) Box(Modifier.weight(1f)) else Day(month, day, days, Modifier.weight(1f))
                    }
                    repeat(WEEK - week.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Day(month: CalendarMonth, day: Int, days: Days, modifier: Modifier) {
    val palette = LocalPalette.current
    val date = month.date(day)
    val chosen = date == days.chosen
    val fill = if (chosen) Modifier.background(palette.accent) else Modifier
    val ring = if (date == days.today) Modifier.border(1.dp, palette.accent, CONTROL_SHAPE) else Modifier
    Box(
        modifier.heightIn(min = TOUCH_TARGET).clip(CONTROL_SHAPE).then(fill).then(ring)
            .clickable(role = Role.Button) { days.pick(date) }
            .semantics { selected = chosen }
            .testTag("${days.tag}-day-$day"),
        contentAlignment = Alignment.Center,
    ) {
        Text(day.toString(), color = if (chosen) palette.onAccent else MaterialTheme.colorScheme.onSurface)
    }
}
