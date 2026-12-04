/*
 * Filename: contract/ImportInputs.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:UseSerializers(StrictIntSerializer::class)

package com.luk3rr.mind.core.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

private const val MAX_TOKEN = 100
private const val MAX_PAGE = 500
private const val MAX_INCLUDED = 5000

/** Which rows of a preview a page asks for. */
@Serializable
enum class RowFilter {
    @SerialName("all")
    ALL,

    @SerialName("valid")
    VALID,

    @SerialName("error")
    ERROR,

    @SerialName("duplicate")
    DUPLICATE,
}

/** `import:previewRows` input. */
@Serializable
data class ImportRowsInput(
    val workspaceId: Int,
    val token: String,
    val status: RowFilter,
    val offset: Int,
    val limit: Int,
) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(token.length <= MAX_TOKEN) { "token is too long" }
        require(offset >= 0) { "no negative offset" }
        require(limit in 1..MAX_PAGE) { "limit is 1 to $MAX_PAGE" }
    }
}

/** `import:commit` input: [includeDuplicates] are the lines of the duplicates to import anyway. */
@Serializable
data class ImportCommitInput(val workspaceId: Int, val token: String, val includeDuplicates: List<Int>) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(token.length <= MAX_TOKEN) { "token is too long" }
        require(includeDuplicates.size <= MAX_INCLUDED && includeDuplicates.all { it >= 1 }) { "lines start at 1" }
    }
}

/** `import:discard` input. */
@Serializable
data class ImportDiscardInput(val workspaceId: Int, val token: String) {
    init {
        require(workspaceId >= 1) { "workspaceId starts at 1" }
        require(token.length <= MAX_TOKEN) { "token is too long" }
    }
}
