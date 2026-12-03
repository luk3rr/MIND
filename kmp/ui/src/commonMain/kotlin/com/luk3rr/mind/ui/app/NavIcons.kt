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
private fun lines(path: String): ImageVector = ImageVector.Builder("nav", VIEW.dp, VIEW.dp, VIEW, VIEW)
    .addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
    .build()

private val icons: Map<Section, ImageVector> by lazy {
    mapOf(
        Section.HOJE to lines("M3 10 L12 3 L21 10 V21 H15 V14 H9 V21 H3 Z"),
        Section.ESTUDAR to lines("M7 4 L20 12 L7 20 Z"),
        Section.PRATICAR to lines("M3 7 L5 9 L8 5 M3 17 L5 19 L8 15 M12 7 H21 M12 17 H21"),
        Section.CADERNO to lines("M12 3 L2 20 H22 Z M12 10 V14 M12 17 H12.01"),
        Section.BIBLIOTECA to lines("M4 4 V20 M9 4 V20 M13 6 V20 M16 6 L21 20"),
        Section.GERAR to lines("M12 3 L14 10 L21 12 L14 14 L12 21 L10 14 L3 12 L10 10 Z"),
        Section.REVISAO to lines("M2 12 C7 4 17 4 22 12 C17 20 7 20 2 12 Z M12 9 a3 3 0 1 0 0.01 0"),
        Section.ITENS to lines("M8 6 H21 M8 12 H21 M8 18 H21 M3 6 H3.01 M3 12 H3.01 M3 18 H3.01"),
        Section.CHAT to lines("M4 4 H20 V16 H9 L4 20 Z"),
        Section.TEMPO to lines("M12 3 a9 9 0 1 0 0.01 0 M12 7 V12 L15 14"),
        Section.ESTATISTICAS to lines("M3 3 V21 H21 M8 17 V13 M13 17 V8 M18 17 V11"),
        Section.CONFIGURACOES to lines(
            "M4 6 H13 M19 6 H20 M16 4 V8 M4 12 H6 M12 12 H20 M9 10 V14 M4 18 H13 M19 18 H20 M16 16 V20",
        ),
        Section.DISPOSITIVOS to lines("M3 5 H15 V15 H3 Z M2 19 H13 M17 9 H22 V20 H17 Z"),
    )
}

internal fun iconOf(section: Section): ImageVector = icons.getValue(section)

internal val collapseIcon: ImageVector by lazy { lines("M11 7 L6 12 L11 17 M18 7 L13 12 L18 17") }
internal val expandIcon: ImageVector by lazy { lines("M6 7 L11 12 L6 17 M13 7 L18 12 L13 17") }
internal val openIcon: ImageVector by lazy { lines("M6 9 L12 15 L18 9") }
