/*
 * Filename: library/MaterialTagService.kt
 * Created on: December 25, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.collapseSpaces

private const val MAX_TAG = 40
private const val MAX_TAGS = 30

/** The tags of the materials. */
internal class MaterialTagService(private val library: LibraryService) {
    /** Adds and takes away tags of every one of the materials; all or nothing. */
    suspend fun change(
        store: WritableWorkspaceStore,
        ids: List<Int>,
        add: List<String>,
        remove: List<String>,
    ): Result<MaterialList> {
        val rows = ids.distinct().map { library.get(store, it) }
        val missing = ids.distinct().zip(rows).firstOrNull { it.second == null }
        val known = tagsInUse(store.materials())
        val adding = add.map { canonical(known, it) }.distinctBy { it.lowercase() }
        val removing = remove.map(::collapseSpaces).distinctBy { it.lowercase() }
        val found = rows.filterNotNull()
        // A tag made from a long folder name can be longer than a typed one, and can still be taken away.
        val problem = when {
            missing != null -> notFound(missing.first)

            removing.any { it.isEmpty() } || adding.any { it.isEmpty() || it.length > MAX_TAG } ->
                invalid("tags", "Cada tag tem de 1 a $MAX_TAG caracteres.")

            adding.isNotEmpty() && found.any { resulting(it.tags, adding, removing).size > MAX_TAGS } ->
                invalid("tags", "Um material pode ter no máximo $MAX_TAGS tags.")

            else -> null
        }
        if (problem != null) return problem
        store.write { found.forEach { changeTags(it.id, adding, removing) } }
        return Result.Ok(library.list(store))
    }

    private fun canonical(known: List<String>, typed: String): String {
        val text = collapseSpaces(typed)
        return known.firstOrNull { it.equals(text, ignoreCase = true) } ?: text
    }

    private fun resulting(current: List<String>, adding: List<String>, removing: List<String>): List<String> =
        (current.filter { tag -> removing.none { it.equals(tag, ignoreCase = true) } } + adding)
            .distinctBy { it.lowercase() }
}

internal fun MaterialRow.hasTag(tag: String) = tags.any { it.equals(tag, ignoreCase = true) }
