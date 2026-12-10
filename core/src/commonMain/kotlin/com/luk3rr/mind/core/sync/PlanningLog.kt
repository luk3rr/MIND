/*
 * Filename: PlanningLog.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import com.luk3rr.mind.core.acervo.MissingCover
import com.luk3rr.mind.core.collections.CollectionsSession
import com.luk3rr.mind.core.planning.PlanningSession

/** The name under which the study planning is exchanged; the ids of workspaces are random and never this one. */
const val PLANNING_SYNC_ID = "planning"

/** How the planning is called in the outcomes and in the history. */
const val PLANNING_NAME = "Planejamento"

/** The name under which the collections of workspaces are exchanged; the ids of workspaces are random. */
const val COLLECTIONS_SYNC_ID = "collections"

/** How the collections are called in the outcomes and in the history. */
const val COLLECTIONS_NAME = "Coleções"

/** The name under which the catalog of books is exchanged; the ids of workspaces are random. */
const val ACERVO_SYNC_ID = "acervo"

/** How the catalog of books is called in the outcomes and in the history. */
const val ACERVO_NAME = "Acervo"

/** The queue of the books asked for, among the groups of the files being fetched. */
const val ACERVO_FILES = ACERVO_SYNC_ID

/** A database that is not tied to a workspace and goes to every paired device. */
interface SharedLog {
    /** The format this app keeps the planning in. */
    val revision: String

    /** Whether this device has a planning. */
    suspend fun exists(): Boolean

    /**
     * Runs [block] over the log of changes of the planning, which is made first when there is none and brought up to
     * date when it is older; no other action of the planning runs meanwhile.
     */
    suspend fun <T> exchanging(block: (ChangeLog) -> T): T
}

/** The study planning, as far as synchronization needs it. */
interface PlanningLog : SharedLog

/** The collections of workspaces, as far as synchronization needs them. */
interface CollectionsLog : SharedLog

/** No collections at all, for what has none to exchange. */
internal object NoCollections : CollectionsLog {
    override val revision = ""

    override suspend fun exists() = false

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = error("there are no collections to exchange")
}

/** A book this device asked for: what to fetch and where it goes. */
class BookDownload(val uid: String, val title: String, val hash: String, val size: Long, val target: FileTarget)

/** The catalog of books as far as synchronization needs it: its rows, and the files that go with them. */
interface AcervoLog : SharedLog {
    /** What the other devices call this one. */
    fun named(deviceName: String)

    /** Puts the catalog straight after what came from the other devices; whether anything changed. */
    suspend fun settle(): Boolean

    /** The covers other devices have and this one does not. */
    suspend fun missingCovers(): List<MissingCover>

    suspend fun storeCover(cover: MissingCover, bytes: ByteArray)

    /**
     * The books asked for that can be fetched now, after the downloads no book wants are thrown away; `null` when
     * nothing can be fetched now (no folder of books, or the catalog cannot be written), and the downloads stay.
     */
    suspend fun downloads(): List<BookDownload>?

    /** Streams the book file or cover with the content [hash] from its byte [from] on; `FILE_MISSING` otherwise. */
    suspend fun serve(hash: String, from: Long, sink: ByteSink)
}

/** No catalog at all, for what has none to exchange. */
internal object NoAcervoLog : AcervoLog {
    override val revision = ""

    override suspend fun exists() = false

    override suspend fun <T> exchanging(block: (ChangeLog) -> T): T = error("there are no books to exchange")

    override fun named(deviceName: String) = Unit

    override suspend fun settle() = false

    override suspend fun missingCovers() = emptyList<MissingCover>()

    override suspend fun storeCover(cover: MissingCover, bytes: ByteArray) = Unit

    override suspend fun downloads(): List<BookDownload>? = null

    override suspend fun serve(hash: String, from: Long, sink: ByteSink) =
        throw SyncException(SyncErrorCode.FILE_MISSING, "There are no books on this device.")
}

/** The planning, the collections and the books: what goes to every paired device without being linked first. */
internal class SharedDatabases(planning: PlanningLog, collections: CollectionsLog, val books: AcervoLog) {
    val all: List<SharedTarget> = listOf(
        SharedTarget(PLANNING_SYNC_ID, PLANNING_NAME, planning),
        SharedTarget(COLLECTIONS_SYNC_ID, COLLECTIONS_NAME, collections),
        SharedTarget(ACERVO_SYNC_ID, ACERVO_NAME, books),
    )

    fun find(syncId: String): SharedTarget? = all.firstOrNull { it.syncId == syncId }

    fun isShared(syncId: String) = all.any { it.syncId == syncId }
}

/** The planning of the core, one action at a time with everything else that uses it. */
internal class CorePlanningLog(private val session: PlanningSession, override val revision: String) : PlanningLog {
    override suspend fun exists() = session.exists()

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = session.exchanging(block)
}

/** The collections of the core, one action at a time with everything else that uses them. */
internal class CoreCollectionsLog(private val session: CollectionsSession, override val revision: String) :
    CollectionsLog {
    override suspend fun exists() = session.exists()

    override suspend fun <T> exchanging(block: (ChangeLog) -> T) = session.exchanging(block)
}
