/*
 * Filename: McpPaceJson.kt
 * Created on: January 1, 2027
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.metrics.DocKey
import com.luk3rr.mind.core.metrics.PACE_WINDOWS
import com.luk3rr.mind.core.metrics.PROJECTION_WINDOW
import com.luk3rr.mind.core.metrics.PaceWindow
import com.luk3rr.mind.core.metrics.Projection
import com.luk3rr.mind.core.metrics.ReadingFacts
import com.luk3rr.mind.core.metrics.Remaining
import com.luk3rr.mind.core.metrics.project
import com.luk3rr.mind.core.metrics.window
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.round

private const val HUNDREDTHS = 100.0

internal fun Double?.rounded(): Double? = this?.let { round(it * HUNDREDTHS) / HUNDREDTHS }

private fun PaceWindow.json(): JsonObject = buildJsonObject {
    put("days", days)
    put("from", from)
    put("to", to)
    put("measuredDays", measuredDays)
    put("pages", pages)
    put("seconds", seconds)
    put("pagesPerHour", pagesPerHour.rounded())
    put("pagesPerDay", pagesPerDay.rounded())
    put("minutesPerDay", minutesPerDay.rounded())
}

private fun Projection.json(): JsonObject = buildJsonObject {
    put("targetDate", targetDate)
    put("daysLeft", daysLeft)
    put("remainingPages", remainingPages)
    put("requiredPagesPerDay", requiredPagesPerDay.rounded())
    put("requiredMinutesPerDay", requiredMinutesPerDay.rounded())
    put("currentPagesPerDay", currentPagesPerDay.rounded())
    put("paceRatio", paceRatio.rounded())
    put("onPace", onPace)
    put("projectedFinish", projectedFinish)
}

/** What the pace of a set of documents is measured with. */
internal class PaceContext(
    val facts: ReadingFacts,
    val today: String,
    val targetDate: String?,
    /** The pages per hour of everything read lately, for the sets that read nothing yet. */
    val overallPagesPerHour: Double?,
)

internal fun JsonObjectBuilder.windows(context: PaceContext, wanted: (DocKey) -> Boolean) {
    put("windows", JsonArray(PACE_WINDOWS.map { context.facts.window(context.today, it, wanted).json() }))
}

/** The pages left under [key], and with a target date what it takes, against the pace of [wanted]. */
internal fun JsonObjectBuilder.remainingOf(
    context: PaceContext,
    key: String,
    left: Remaining,
    wanted: (DocKey) -> Boolean,
) {
    put(
        key,
        buildJsonObject {
            put("remainingPages", left.pages)
            put("documents", left.documents)
            put("documentsWithUnknownPages", left.unknownDocuments)
            val target = context.targetDate ?: return@buildJsonObject
            val window = context.facts.window(context.today, PROJECTION_WINDOW, wanted)
            val own = window.pagesPerHour?.takeIf { it > 0 }
            put("pagesPerHourFrom", if (own != null) "own" else "overall")
            put(
                "projection",
                project(left.pages, context.today, target, window, own ?: context.overallPagesPerHour).json(),
            )
        },
    )
}
