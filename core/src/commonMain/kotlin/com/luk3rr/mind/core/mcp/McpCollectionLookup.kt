/*
 * Filename: McpCollectionLookup.kt
 * Created on: December 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.collections.CollectionName
import com.luk3rr.mind.core.collections.CollectionView
import com.luk3rr.mind.core.collections.CollectionsView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.Refused
import com.luk3rr.mind.core.store.CollectionRow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val NOT_WRITABLE = "The collections are read-only here: nothing can be changed."

/** The collection a call names by uid or by name (compared in small letters). */
internal fun CollectionsView.named(uid: String?, name: String?): Result<CollectionView> {
    if ((uid == null) == (name == null)) return invalid("Say the collection with either collectionUid or collection.")
    val matches = collections.filter { if (uid != null) it.uid == uid else it.name.equals(name?.trim(), true) }
    return matches.one(uid ?: name.orEmpty())
}

/** A collection named by its uid or else by its name, for the argument that takes either. */
internal fun CollectionsView.namedEither(text: String): Result<CollectionView> = collection(text)?.let { Result.Ok(it) }
    ?: collections.filter { it.name.equals(text.trim(), true) }.one(text)

private fun List<CollectionView>.one(wanted: String): Result<CollectionView> = when (size) {
    0 -> invalid("There is no collection '$wanted' (see list_collections; create_collection makes one).")
    1 -> Result.Ok(single())
    else -> invalid("More than one collection is called '$wanted'; use collectionUid: ${joinToString { it.uid }}.")
}

/** The collections, when they may be changed. */
internal suspend fun McpToolKit.writableCollections(): Result<CollectionsView> =
    when (val view = core.collections.load()) {
        is Result.Fail -> view
        is Result.Ok -> if (view.data.writable) view else invalid(NOT_WRITABLE)
    }

/** The name a new or renamed collection would keep, by the rules of the app. */
internal fun CollectionsView.checkedName(raw: String, except: String? = null): Result<String> = try {
    val others = collections.map { CollectionRow(it.uid, it.name, "", deleted = false) }
    Result.Ok(CollectionName.checked(raw, others, except))
} catch (refused: Refused) {
    refused.failure
}

internal fun collectionRef(collection: CollectionView): JsonObject = buildJsonObject {
    put("uid", collection.uid)
    put("name", collection.name)
}

/** The collections a workspace of this device is in, as the workspaces show them. */
internal fun CollectionsView.refsOf(workspaceId: Int): JsonArray = JsonArray(of(workspaceId).map(::collectionRef))

internal fun McpToolKit.dryRunOf(tool: String, wouldReturn: JsonElement): JsonElement = buildJsonObject {
    put("dryRun", true)
    put("tool", tool)
    put("wouldReturn", wouldReturn)
}
