/*
 * Filename: NavIcons.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val VIEW = 24f
private const val STROKE = 2f

/** A drawing of lines on a 24 by 24 grid; the place that shows it chooses the color. */
internal fun lines(path: String): ImageVector = ImageVector.Builder("nav", VIEW.dp, VIEW.dp, VIEW, VIEW)
    .addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
    .build()

private val icons: Map<MenuEntry, ImageVector> by lazy {
    mapOf(
        MenuEntry.HOJE to lines("M3 10 L12 3 L21 10 V21 H15 V14 H9 V21 H3 Z"),
        MenuEntry.PLANO to lines("M3 6 L5 8 L9 4 M12 6 H21 M3 12 L5 14 L9 10 M12 12 H21 M4 18 H8 M12 18 H21"),
        MenuEntry.BIBLIOTECA to lines("M4 4 V20 M9 4 V20 M13 6 V20 M16 6 L21 20"),
        MenuEntry.GERAR to lines("M12 3 L14 10 L21 12 L14 14 L12 21 L10 14 L3 12 L10 10 Z"),
        MenuEntry.ESTUDAR to lines("M7 4 L20 12 L7 20 Z"),
        MenuEntry.ESTATISTICAS to lines("M3 3 V21 H21 M8 17 V13 M13 17 V8 M18 17 V11"),
        MenuEntry.CHAT to lines("M4 4 H20 V16 H9 L4 20 Z"),
        MenuEntry.CONFIGURACOES to lines(
            "M4 6 H13 M19 6 H20 M16 4 V8 M4 12 H6 M12 12 H20 M9 10 V14 M4 18 H13 M19 18 H20 M16 16 V20",
        ),
    )
}

internal fun iconOf(entry: MenuEntry): ImageVector = icons.getValue(entry)

internal val collapseIcon: ImageVector by lazy { lines("M11 7 L6 12 L11 17 M18 7 L13 12 L18 17") }
internal val expandIcon: ImageVector by lazy { lines("M6 7 L11 12 L6 17 M13 7 L18 12 L13 17") }
internal val openIcon: ImageVector by lazy { lines("M6 9 L12 15 L18 9") }
internal val switchIcon: ImageVector by lazy { lines("M7 9 L12 4 L17 9 M7 15 L12 20 L17 15") }
internal val moonIcon: ImageVector by lazy { lines("M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z") }
internal val sunIcon: ImageVector by lazy {
    lines(
        "M16 12a4 4 0 1 0-8 0a4 4 0 1 0 8 0 M12 2v2 M12 20v2 M2 12h2 M20 12h2 " +
            "M5 5l1.5 1.5 M17.5 17.5L19 19 M19 5l-1.5 1.5 M6.5 17.5L5 19",
    )
}
