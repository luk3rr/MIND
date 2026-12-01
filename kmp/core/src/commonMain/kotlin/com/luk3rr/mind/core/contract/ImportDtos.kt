/*
 * Filename: contract/ImportDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where a row of a preview stands. */
@Serializable
enum class RowStatus {
    @SerialName("valid")
    VALID,

    @SerialName("error")
    ERROR,

    @SerialName("duplicate")
    DUPLICATE,
}

/** One row of a preview as the screen sees it. */
@Serializable
data class PreviewRow(
    val line: Int,
    val status: RowStatus,
    val text: String,
    val topic: String?,
    val topicIsNew: Boolean,
    /** Why the row is an error or a duplicate; `null` for a valid row. */
    val problem: String?,
    /** What was left out of a row that is imported anyway (a picture the zip lacks). */
    val warning: String? = null,
)

@Serializable
data class PreviewTotals(
    val rows: Int,
    val valid: Int,
    val errors: Int,
    val duplicates: Int,
    /** Pictures of the zip that the valid rows use, each counted once (only for a `.zip`). */
    val images: Int? = null,
    /** Pictures named in a column that the zip does not have or cannot use (only for a `.zip`). */
    val missingImages: Int? = null,
)

/** What reading a file came to; it waits for a confirmation under [token]. */
@Serializable
data class ImportPreview(
    val token: String,
    val fileName: String,
    val totals: PreviewTotals,
    val newTopics: List<String>,
    val rows: List<PreviewRow>,
    val truncated: Boolean,
)

/** A page of the rows of a preview. */
@Serializable
data class RowPage(val rows: List<PreviewRow>, val total: Int)

/** What a confirmed import did. */
@Serializable
data class ImportOutcome(
    val imported: Int,
    val skippedDuplicates: Int,
    val skippedErrors: Int,
    val topicsCreated: Int,
    val images: Int? = null,
)
