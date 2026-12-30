/*
 * Filename: McpFakes.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.LibraryApi
import com.luk3rr.mind.core.MaterialImportApi
import com.luk3rr.mind.core.MaterialTagApi
import com.luk3rr.mind.core.ReviewApi
import com.luk3rr.mind.core.TopicsApi
import com.luk3rr.mind.core.contract.AnalysisInfo
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.BulkResult
import com.luk3rr.mind.core.contract.DiscardedFlag
import com.luk3rr.mind.core.contract.EmptyOutput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ItemInfo
import com.luk3rr.mind.core.contract.ItemList
import com.luk3rr.mind.core.contract.ItemStatus
import com.luk3rr.mind.core.contract.MaterialIdInput
import com.luk3rr.mind.core.contract.MaterialImportOutput
import com.luk3rr.mind.core.contract.MaterialList
import com.luk3rr.mind.core.contract.MaterialRenameInput
import com.luk3rr.mind.core.contract.MaterialSubjectInput
import com.luk3rr.mind.core.contract.MaterialTagsInput
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.RestoredStatus
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewIdsInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.core.contract.ReviewResult
import com.luk3rr.mind.core.contract.SubjectInfo
import com.luk3rr.mind.core.contract.SubjectSource
import com.luk3rr.mind.core.contract.TopicInfo
import com.luk3rr.mind.core.contract.TopicList
import com.luk3rr.mind.core.contract.TopicRenameInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ingestion.MaterialFile

/** Files of a computer kept in memory, by path. */
internal class MemoryFiles(val contents: MutableMap<String, String> = mutableMapOf()) : ImportFiles {
    override fun file(path: String): Result<ImportSource> = contents[path]?.let { text ->
        val name = path.substringAfterLast('/')
        Result.Ok(ImportSource(path, name, text.length.toLong()) { text.encodeToByteArray() })
    } ?: fail(ErrorCode.VALIDATION_ERROR, "path: not found.")

    override fun folder(path: String, recursive: Boolean): Result<ImportListing> = Result.Ok(
        ImportListing(
            contents.keys.filter { it.startsWith("$path/") }.sorted().map { (file(it) as Result.Ok).data },
            emptyList(),
        ),
    )

    override fun sha256(path: String): String? = contents[path]

    override fun size(path: String): Long? = contents[path]?.length?.toLong()
}

private fun missing(): Result.Fail = fail(ErrorCode.VALIDATION_ERROR, "there is nothing with that id.")

private fun <T> unused(): T = error("not used by the tools under test")

/** Materials of two workspaces kept in memory, with their files. */
internal class MemoryLibrary(private val files: MemoryFiles) :
    MaterialImportApi,
    MaterialTagApi {
    val materials = mutableMapOf<Int, MutableList<MaterialView>>()
    private val paths = mutableMapOf<Int, String>()
    private var next = 1

    fun add(workspaceId: Int, title: String, text: String, kind: String = "text", status: String = "indexed"): Int {
        val id = next++
        val path = "/app/$id/$title.md"
        files.contents[path] = text
        paths[id] = path
        val subject = SubjectInfo("Direito", SubjectSource.INFORMED, "Direito", null)
        val analysis = AnalysisInfo(AnalysisState.NONE, null, null, null, null)
        materials.getOrPut(workspaceId) { mutableListOf() } += MaterialView(
            id, title, kind, "$title.md", status, null, text.length, null, null, null, null, "2026-01-01", null,
            subject, analysis, null, 1,
        )
        return id
    }

    private fun list(workspaceId: Int) = MaterialList(materials[workspaceId].orEmpty().toList(), emptyList())

    private fun change(workspaceId: Int, id: Int, change: (MaterialView) -> MaterialView): Result<MaterialView> {
        val rows = materials[workspaceId] ?: return missing()
        val at = rows.indexOfFirst { it.id == id }
        if (at < 0) return missing()
        rows[at] = change(rows[at])
        return Result.Ok(rows[at])
    }

    val library = object : LibraryApi {
        override suspend fun list(input: WorkspaceOnlyInput) = Result.Ok(list(input.workspaceId))

        override suspend fun rename(input: MaterialRenameInput) =
            change(input.workspaceId, input.id) { it.copy(title = input.title) }

        override suspend fun setSubject(input: MaterialSubjectInput) = change(input.workspaceId, input.id) { it }

        override suspend fun setRead(input: com.luk3rr.mind.core.contract.MaterialReadInput) =
            change(input.workspaceId, input.id) { it.copy(read = input.read) }

        override suspend fun delete(input: MaterialIdInput): Result<EmptyOutput> {
            materials[input.workspaceId]?.removeAll { it.id == input.id }
            return Result.Ok(EmptyOutput())
        }

        override suspend fun setChunkLabel(input: com.luk3rr.mind.core.contract.ChunkLabelInput) = unused<Nothing>()

        override suspend fun chunks(input: com.luk3rr.mind.core.contract.ChunksInput) = unused<Nothing>()

        override suspend fun search(input: com.luk3rr.mind.core.contract.SearchInput) = unused<Nothing>()
    }

    override suspend fun importFiles(workspaceId: Int, files: List<MaterialFile>): Result<MaterialImportOutput> {
        val added = files.map { file ->
            val title = file.title ?: file.name.substringBeforeLast('.')
            val id = add(workspaceId, title, file.bytes.decodeToString())
            materials.getValue(workspaceId).single { it.id == id }
        }
        return Result.Ok(MaterialImportOutput(added, emptyList()))
    }

    override suspend fun originals(workspaceId: Int) =
        Result.Ok(materials[workspaceId].orEmpty().map { it.id to paths.getValue(it.id) })

    override suspend fun analyze(input: MaterialIdInput) = unused<Nothing>()

    override suspend fun awaitJobs() = Unit

    override suspend fun changeTags(input: MaterialTagsInput): Result<MaterialList> {
        input.ids.forEach { id -> change(input.workspaceId, id) { it.copy(tags = it.tags + input.add) } }
        return Result.Ok(list(input.workspaceId))
    }
}

/** One card kept in memory, as the review and the list of items show it. */
internal class MemoryItems {
    var item = ReviewItem(
        1, 1, "card", "qa", "Antes?", "Sim", "approved", null, "", null, "", null, null, false, "manual",
        "2026-01-01", "2026-01-01", emptyList(), null,
    )
    var topics = mutableListOf(TopicInfo(1, "Sintaxe", 0, 0))

    fun list() = ItemList(
        listOf(
            ItemInfo(
                item.id, item.kind, item.subtype, item.front, item.back, item.status, null, item.topic, 1, null,
                false, item.createdAt, item.origin, "", null, false,
            ),
        ),
    )

    private fun found(id: Int): Result<ReviewDetail> =
        if (id == item.id) Result.Ok(ReviewDetail(item, null)) else missing()

    val review = object : ReviewApi {
        override suspend fun get(input: ReviewItemInput) = found(input.itemId)

        override suspend fun edit(input: ReviewEditInput): Result<ReviewItem> {
            item = item.copy(front = input.front, back = input.back, topic = input.topic ?: item.topic)
            return Result.Ok(item)
        }

        override suspend fun discardApproved(input: ReviewItemInput): Result<DiscardedFlag> {
            item = item.copy(status = "discarded")
            return Result.Ok(DiscardedFlag(true))
        }

        override suspend fun discard(input: ReviewIdsInput): Result<ReviewResult> {
            item = item.copy(status = "discarded")
            return Result.Ok(ReviewResult(0, 1, 0))
        }

        override suspend fun restore(input: ReviewItemInput): Result<RestoredStatus> {
            item = item.copy(status = "approved")
            return Result.Ok(RestoredStatus(ItemStatus.APPROVED))
        }

        override suspend fun bulk(input: BulkInput): Result<BulkResult> {
            item = item.copy(topic = input.topic)
            return Result.Ok(BulkResult(input.ids.size, 0))
        }

        override suspend fun generations(input: WorkspaceOnlyInput) = unused<Nothing>()

        override suspend fun list(input: com.luk3rr.mind.core.contract.ReviewListInput) = unused<Nothing>()

        override suspend fun approve(input: ReviewIdsInput) = unused<Nothing>()

        override suspend fun approveAll(input: com.luk3rr.mind.core.contract.ReviewRunInput) = unused<Nothing>()
    }

    val topicsApi = object : TopicsApi {
        override suspend fun list(input: WorkspaceOnlyInput) = Result.Ok(TopicList(topics.toList()))

        override suspend fun create(workspaceId: Int, name: String): Result<TopicInfo> {
            val topic = TopicInfo(topics.size + 1, name, 0, 0)
            topics += topic
            return Result.Ok(topic)
        }

        override suspend fun rename(input: TopicRenameInput): Result<TopicInfo> =
            Result.Ok(TopicInfo(input.topicId, input.name, 0, 0))

        override suspend fun merge(input: com.luk3rr.mind.core.contract.TopicMergeInput) = unused<Nothing>()

        override suspend fun delete(input: com.luk3rr.mind.core.contract.TopicDeleteInput) = unused<Nothing>()
    }
}

/** A core whose materials, items and topics are the ones in memory. */
internal class FakeWorkspaceCore(base: CoreApi, private val memory: MemoryLibrary, private val items: MemoryItems) :
    CoreApi by base {
    override val library: LibraryApi get() = memory.library
    override val materials: MaterialImportApi get() = memory
    override val tags: MaterialTagApi get() = memory
    override val review: ReviewApi get() = items.review
    override val topics: TopicsApi get() = items.topicsApi

    override suspend fun openWorkspace(workspaceId: Int) = Result.Ok(
        com.luk3rr.mind.core.WorkspaceSession(workspaceId, "Fictício", false),
    )

    override suspend fun listItems(workspaceId: Int) = Result.Ok(items.list())
}
