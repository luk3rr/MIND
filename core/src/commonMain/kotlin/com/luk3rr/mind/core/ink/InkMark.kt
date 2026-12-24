/*
 * Filename: ink/InkMark.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.ink

import kotlinx.serialization.Serializable

/** What a mark on a page is. */
@Serializable
enum class InkKind { PEN, HIGHLIGHTER, RECTANGLE, ELLIPSE, TRIANGLE }

/**
 * How a mark looks and where it is. [points] are `x0, y0, x1, y1…` in points of the page, so they do not depend on the
 * zoom or the screen: the path of a stroke, or two opposite corners of a shape. [color] is `0xRRGGBB`, [width] and
 * [glow] are in points of the page and [alpha] goes from 0 to 1.
 */
@Serializable
data class InkShape(
    val kind: InkKind,
    val color: Int,
    val width: Float,
    val alpha: Float = 1f,
    val glow: Float = 0f,
    val points: List<Float>,
)

/** One mark on a page of a document; an erased one is kept as [deleted], so the erasing reaches the other devices. */
data class InkMark(
    val uid: String,
    val page: Int,
    val shape: InkShape,
    /** When it was drawn (ISO-8601): the older a mark, the further below it is painted. */
    val createdAt: String,
    val deleted: Boolean = false,
)

/** The document the marks are on. */
sealed interface InkDocument {
    data class Material(val workspaceId: Int, val materialId: Int) : InkDocument

    data class Book(val uid: String) : InkDocument
}
