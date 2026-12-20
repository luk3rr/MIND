/*
 * Filename: McpReadTools.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.ChunksInput
import com.luk3rr.mind.core.contract.ErrorsListInput
import com.luk3rr.mind.core.contract.ReviewListInput
import com.luk3rr.mind.core.contract.SearchInput
import com.luk3rr.mind.core.contract.StudyNextInput
import com.luk3rr.mind.core.contract.StudyTodayInput
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import kotlinx.serialization.Serializable

@Serializable
internal data class CardRef(val workspaceId: Int, val itemId: Int)

@Serializable
internal data class UrlImport(val workspaceId: Int, val url: String)

@Serializable
internal data class TextImport(val workspaceId: Int, val name: String, val text: String)

@Serializable
internal data class SubjectNew(val title: String)

internal fun McpToolKit.readTools(): List<McpTool> = listOf(
    plain<com.luk3rr.mind.core.contract.WorkspaceList>(
        "list_workspaces",
        "List the workspaces of the data folder.",
        schemaOf(),
    ) { core.listWorkspaces() },
    tool<WorkspaceOnlyInput, com.luk3rr.mind.core.contract.ItemList>(
        "list_items",
        "List the cards and questions of a workspace.",
        schemaOf(WORKSPACE),
    ) { input -> core.listItems(input.workspaceId) },
    tool<CardRef, com.luk3rr.mind.core.contract.CardView>(
        "get_card",
        "Show one item with its text and its schedule.",
        schemaOf(WORKSPACE, Arg("itemId", INT, "The item")),
    ) { input -> core.cardView(input.workspaceId, input.itemId) },
    tool<WorkspaceOnlyInput, com.luk3rr.mind.core.contract.TopicList>(
        "list_topics",
        "List the topics of a workspace and how many items each has.",
        schemaOf(WORKSPACE),
    ) { core.topics.list(it) },
    tool<WorkspaceOnlyInput, com.luk3rr.mind.core.contract.MaterialList>(
        "list_materials",
        "List the study materials (PDFs, notes, pages) of a workspace.",
        schemaOf(WORKSPACE),
    ) { core.library.list(it) },
    tool<ChunksInput, com.luk3rr.mind.core.contract.ChunkPage>(
        "material_chunks",
        "Read the text of a material by pieces.",
        schemaOf(
            WORKSPACE,
            Arg("materialId", INT, "The material"),
            Arg("offset", INT, "First piece to read", false),
            Arg("limit", INT, "How many pieces", false),
        ),
    ) { core.library.chunks(it) },
    tool<SearchInput, com.luk3rr.mind.core.contract.SearchOutput>(
        "search_library",
        "Search the text of the materials of a workspace.",
        schemaOf(WORKSPACE, Arg("query", STR, "Words to look for"), Arg("limit", INT, "Most results", false)),
    ) { core.library.search(it) },
)

internal fun McpToolKit.studyTools(): List<McpTool> = listOf(
    tool<StudyTodayInput, com.luk3rr.mind.core.contract.TodayStudy>(
        "study_today",
        "What is due to study today in a workspace.",
        schemaOf(WORKSPACE),
    ) { core.study.today(it) },
    tool<WorkspaceOnlyInput, com.luk3rr.mind.core.contract.TodaySummary>(
        "study_summary",
        "The counts of the day: reviews done, new cards, time studied.",
        schemaOf(WORKSPACE),
    ) { core.study.summary(it) },
    tool<StudyNextInput, com.luk3rr.mind.core.contract.StudyNextOutput>(
        "study_next",
        "The next card to study. It does not rate the card.",
        schemaOf(WORKSPACE),
    ) { core.study.next(it) },
    tool<WorkspaceOnlyInput, com.luk3rr.mind.core.contract.RunList>(
        "review_runs",
        "The generation runs of a workspace, whose items wait for review.",
        schemaOf(WORKSPACE),
    ) { core.review.generations(it) },
    tool<ReviewListInput, com.luk3rr.mind.core.contract.ReviewList>(
        "review_list",
        "The items of one generation run.",
        schemaOf(WORKSPACE, Arg("runId", INT, "The run (see review_runs)")),
    ) { core.review.list(it) },
    tool<ErrorsListInput, com.luk3rr.mind.core.contract.ErrorsList>(
        "notebook_errors",
        "The notebook of mistakes: questions answered wrongly.",
        schemaOf(WORKSPACE, Arg("topicId", INT, "Only this topic", false)),
    ) { core.notebook.list(it) },
    plain<com.luk3rr.mind.core.planning.PlanView>(
        "study_plan",
        "The study plan: the subjects in order and the current one.",
        schemaOf(),
    ) { core.planning.load() },
)
