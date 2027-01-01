/*
 * Filename: mentions/MentionIndex.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mentions

import com.luk3rr.mind.core.listing.NaturalKey
import com.luk3rr.mind.core.listing.plain

/** Whether what a mention points to can be reached from this device. */
enum class MentionStatus {
    FOUND,

    /** Deleted, or not yet arrived on this device. */
    MISSING,

    /** It may be there, in something this device cannot read now (a workspace of an earlier version). */
    UNREADABLE,
}

/** A thing that can be mentioned. */
data class MentionTarget(
    val kind: MentionKind,
    /** The identifier of the thing; the material id is [MentionRef.uid] of a material. */
    val uid: String,
    val name: String,
    /** Where it is: the workspace, the subject, the catalog or the plan. */
    val where: String,
    /** The identity of its workspace; `null` for what has none, or a workspace not yet given one. */
    val workspaceUid: String? = null,
    /** The workspace of a material on this device, its local number and its kind (`pdf`, `md`...). */
    val workspaceId: Int? = null,
    val materialId: Int? = null,
    val materialKind: String? = null,
    /** Other words it is found by, such as the identifiers a card had. */
    val aliases: List<String> = emptyList(),
    /** How many pages it has, when that is known. */
    val pages: Int? = null,
    /** Of an archived workspace: what already mentions it still opens, but it is not offered again. */
    val archived: Boolean = false,
) {
    /**
     * Whether a page of it can be cited, and a window of its own can show it: it is a PDF. A book says in
     * [materialKind] the format it opens with, when it is known.
     */
    val paged: Boolean get() = materialKind == "pdf" || (kind == MentionKind.BOOK && materialKind == null)

    /** The page to cite when [asked]: none when it has no pages, and never beyond the last one. */
    fun pageFor(asked: Int?): Int? = asked?.takeIf { paged && it > 0 }?.coerceAtMost(pages ?: asked)

    /** `null` for a material of a workspace without an identity yet; [MentionsApi.link] gives it one. */
    val ref: MentionRef?
        get() = if (kind == MentionKind.MATERIAL) {
            workspaceUid?.let { MentionRef(kind, uid, it) }
        } else {
            MentionRef(kind, uid)
        }
}

data class ResolvedMention(val status: MentionStatus, val target: MentionTarget? = null)

private const val DEFAULT_LIMIT = 30

/** What can be mentioned at one moment, and what could not be read. */
class MentionIndex(
    val targets: List<MentionTarget> = emptyList(),
    private val unreadableKinds: Set<MentionKind> = emptySet(),
    private val unreadableWorkspaces: Set<String> = emptySet(),
    /** Whether there is a workspace that could not be read and whose identity is not known. */
    private val unknownWorkspaces: Boolean = false,
) {
    private val byRef = targets.mapNotNull { target -> target.ref?.let { it to target } }.toMap()

    fun resolve(ref: MentionRef): ResolvedMention {
        byRef[ref]?.let { return ResolvedMention(MentionStatus.FOUND, it) }
        val hidden = ref.kind in unreadableKinds ||
            (ref.kind == MentionKind.MATERIAL && (ref.workspaceUid in unreadableWorkspaces || unknownWorkspaces))
        return ResolvedMention(if (hidden) MentionStatus.UNREADABLE else MentionStatus.MISSING)
    }

    fun name(ref: MentionRef): String? = byRef[ref]?.name

    /**
     * The targets whose name has every word of [query], ignoring case and accents: first those of the workspace
     * [preferred], then those whose name starts with what was typed.
     */
    fun search(
        query: String,
        preferred: Int? = null,
        kinds: Set<MentionKind> = MentionKind.entries.toSet(),
        limit: Int = DEFAULT_LIMIT,
    ): List<MentionTarget> {
        val typed = plain(query.trim())
        val words = typed.split(' ').filter { it.isNotEmpty() }
        return targets.asSequence()
            .filter { it.kind in kinds && !it.archived }
            .filter { target ->
                val text = plain((listOf(target.name) + target.aliases).joinToString(" "))
                words.all { it in text }
            }
            .sortedWith(
                compareBy<MentionTarget> { preferred == null || it.workspaceId != preferred }
                    .thenBy { !plain(it.name).startsWith(typed) }
                    .thenBy { NaturalKey(it.name) },
            )
            .take(limit)
            .toList()
    }
}
