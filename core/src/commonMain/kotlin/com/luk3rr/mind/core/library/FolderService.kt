/*
 * Filename: library/FolderService.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.library

import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.store.MaterialRow
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.text.collapseSpaces

private const val MAX_FOLDER_NAME = 80
private const val MAX_TAG = 40
private const val MAX_TAGS = 30

private fun missingFolder() = invalid("folderId", "Essa pasta não existe mais.")

/** What the move of materials to a folder asks for. */
private class Destination(val folderId: Int?, val newName: String?)

/** The folders of the materials and their tags. */
internal class FolderService(private val library: LibraryService) {
    private suspend fun nameProblem(store: WorkspaceStore, name: String, exceptId: Int?): Result.Fail? = when {
        name.isEmpty() -> invalid("name", "O nome da pasta não pode ser vazio.", "Informe um nome.")

        name.length > MAX_FOLDER_NAME ->
            invalid(
                "name",
                "O nome da pasta pode ter no máximo $MAX_FOLDER_NAME caracteres.",
                "No máximo $MAX_FOLDER_NAME caracteres.",
            )

        store.folders().any { it.id != exceptId && it.name.equals(name, ignoreCase = true) } ->
            invalid("name", "Já existe uma pasta com esse nome.")

        else -> null
    }

    suspend fun create(store: WritableWorkspaceStore, raw: String): Result<FolderView> {
        val name = collapseSpaces(raw)
        val problem = nameProblem(store, name, null)
        if (problem != null) return problem
        return Result.Ok(FolderView(store.write { insertFolder(name) }, name, 0))
    }

    suspend fun rename(store: WritableWorkspaceStore, id: Int, raw: String): Result<FolderView> {
        val folder = store.folders().firstOrNull { it.id == id }
        val name = collapseSpaces(raw)
        val problem = if (folder == null) missingFolder() else nameProblem(store, name, id)
        if (problem != null || folder == null) return problem ?: missingFolder()
        store.write { renameFolder(id, name) }
        return Result.Ok(FolderView(id, name, folder.materialCount))
    }

    /** Deletes the folder; its materials stay, in no folder. */
    suspend fun delete(store: WritableWorkspaceStore, id: Int): Result<EmptyOutput> {
        if (store.folders().none { it.id == id }) return missingFolder()
        store.write { deleteFolder(id) }
        return Result.Ok(EmptyOutput())
    }

    /** Moves the materials to [folderId], to a new folder called [newName], or out of any folder; all or nothing. */
    suspend fun move(
        store: WritableWorkspaceStore,
        ids: List<Int>,
        folderId: Int?,
        newName: String?,
    ): Result<MaterialList> {
        val missing = ids.firstOrNull { library.get(store, it) == null }
        val name = newName?.let(::collapseSpaces)
        val problem = when {
            missing != null -> notFound(missing)
            folderId != null && store.folders().none { it.id == folderId } -> missingFolder()
            name != null -> nameProblem(store, name, null)
            else -> null
        }
        if (problem != null) return problem
        val to = Destination(folderId, name)
        store.write { moveMaterials(ids.distinct(), to.newName?.let { insertFolder(it) } ?: to.folderId) }
        return Result.Ok(library.list(store))
    }

    /** Adds and takes away tags of every one of the materials; all or nothing. */
    suspend fun changeTags(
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
        val problem = when {
            missing != null -> notFound(missing.first)

            (adding + removing).any { it.isEmpty() || it.length > MAX_TAG } ->
                invalid("tags", "Cada tag tem de 1 a $MAX_TAG caracteres.")

            found.any { resulting(it.tags, adding, removing).size > MAX_TAGS } ->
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
