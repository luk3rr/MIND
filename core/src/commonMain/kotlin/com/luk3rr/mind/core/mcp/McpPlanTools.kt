/*
 * Filename: McpPlanTools.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.planning.PlanningDryRun
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A tool of the planning: it has no workspace; a write of it runs its dry run inside an undone transaction. */
internal fun McpToolKit.planTool(
    name: String,
    description: String,
    schema: JsonObject,
    writes: Boolean,
    /** Shapes the answer once its links are written, which change its size. */
    shape: (JsonObject, JsonElement) -> JsonElement = { _, answer -> answer },
    call: suspend (JsonObject) -> Result<JsonElement>,
): McpTool {
    val resolving: suspend (JsonObject) -> Result<JsonElement> = { args ->
        call(withUids(args)).map { shape(args, withLinks(it)) }
    }
    return McpTool(
        name,
        description,
        schema,
        writes,
        preview = if (writes) {
            { args ->
                withContext(PlanningDryRun()) { resolving(args) }.map { wouldReturn ->
                    buildJsonObject {
                        put("dryRun", true)
                        put("tool", name)
                        put("wouldReturn", wouldReturn)
                        put("note", "Nothing was saved; identifiers shown for new things are not kept.")
                    }
                }
            }
        } else {
            null
        },
        run = resolving,
    )
}

internal fun McpToolKit.planReadTools(): List<McpTool> = listOf(
    planTool(
        "study_plan",
        "The study plan: the subjects of the queue in order (uid, title, whether it is the current one, days since " +
            "it was seen) and which one is current and next. Use list_plan_subjects for the boards.",
        schemaOf(),
        writes = false,
    ) { loaded { plan -> Result.Ok(queueJson(plan)) } },
    planTool(
        "list_plan_subjects",
        "The subjects of the plan that are not archived, each with its columns (uid, name, state todo|doing|done, " +
            "number of tasks), and the markers there are. includeArchived adds 'archived', with archivedAt.",
        schemaOf(Arg("includeArchived", BOOL, "Also list the archived subjects", false)),
        writes = false,
    ) { args -> decode<PlanSubjectList>(args) { listSubjects(it) } },
    planTool(
        "list_plan_tasks",
        "Tasks of the plan with id (such as PORT-12), title, description, column, subject, markers, tags, due " +
            "date, parent and position. Filters are optional and all hold. An id may be given as uid. Cut at 'limit' " +
            "and at the size of an answer: then 'truncated' is true and 'nextOffset' is the offset to ask next. " +
            "summary true leaves out descriptions and links.",
        schemaOf(
            *SUBJECT_ARGS,
            Arg("prefix", STR, "Only the cards whose id starts with this prefix, such as PORT", false),
            Arg("lane", STR, "Column name", false),
            Arg("state", STR, "Column state: todo, doing or done", false),
            Arg("marker", STR, "Only tasks with this marker", false),
            Arg("tag", STR, "Only tasks with this tag", false),
            Arg("dueFrom", STR, "Due on or after this day (yyyy-mm-dd)", false),
            Arg("dueTo", STR, "Due on or before this day (yyyy-mm-dd)", false),
            Arg("includeSubtasks", BOOL, "Default true; false lists only top level tasks", false),
            Arg("parentUid", STR, "Only the subtasks of this task", false),
            Arg("limit", INT, "Most tasks to answer (default $DEFAULT_LIMIT, up to $MAX_LIMIT)", false),
            Arg("offset", INT, "Tasks to skip", false),
            Arg("includeArchived", BOOL, "Also answer the archived cards, in 'archived'", false),
            Arg("summary", BOOL, "Default false; true leaves out each description and its links", false),
        ),
        writes = false,
        shape = ::fitTaskList,
    ) { args -> decode<PlanTaskQuery>(args) { query -> loaded { plan -> tasksJson(plan, query) } } },
    planTaskTool(),
)

private fun McpToolKit.planTaskTool(): McpTool = planTool(
    "get_plan_task",
    "One task of the plan with its subtasks, named by taskUid or by id (PORT-12, or just the number with its " +
        "subject).",
    schemaOf(
        Arg("taskUid", STR, "The task: its uid or its id, such as PORT-12", false),
        Arg("id", STR, "Or the id shown on the card: PORT-12, or 12 together with the subject", false),
        *SUBJECT_ARGS,
    ),
    writes = false,
    shape = { _, answer -> fitTask(answer) },
) { args ->
    decode<PlanTaskFind>(args) { wanted ->
        loaded { plan ->
            when (val found = plan.findOne(wanted)) {
                is Result.Fail -> found

                is Result.Ok -> Result.Ok(
                    JsonObject(
                        plan.taskJson(found.data) +
                            ("subtasks" to JsonArray(plan.subtasksOf(found.data).map { plan.taskJson(it) })),
                    ),
                )
            }
        }
    }
}

internal fun McpToolKit.linkReadTools(): List<McpTool> = listOf(
    planTool(
        "search_link_targets",
        "Find what a task description can link to: materials of any workspace, books, cards of the plan and " +
            "subjects. Each target has a 'ref' for add_plan_task_links and, mostly, the 'markdown' that writes the " +
            "link inside a description.",
        schemaOf(
            Arg("query", STR, "Words of the name; empty lists everything", false),
            Arg("type", STR, "material, book, card or subject", false),
            Arg("workspaceId", INT, "List the materials of this workspace first", false),
            Arg("limit", INT, "Most targets (default 30, up to 100)", false),
            Arg(
                "page",
                INT,
                "Page to cite: the markdown of books with a PDF and PDF materials that have it goes to it",
                false,
            ),
        ),
        writes = false,
    ) { args -> decode<LinkSearch>(args) { searchLinkTargets(it) } },
)

internal fun McpToolKit.planWriteTools(): List<McpTool> =
    planSubjectTools() + planQueueTools() + planLinkTools() + planLaneTools() + planCreateTools() +
        planChangeTools() + planMoveTools() +
        planBatchTools() + planColumnTools() + planArchiveTools()

private fun McpToolKit.planSubjectTools(): List<McpTool> = listOf(
    planTool(
        "create_plan_subject",
        "Add a subject to the study plan, at the end of the queue, with the columns A fazer, Fazendo and Feito. " +
            "Answers the subject created.",
        schemaOf(Arg("title", STR, "Its name")),
        writes = true,
    ) { args ->
        decode<SubjectNew>(args) { input ->
            changed(core.planning.createSubject(input.title)) { plan ->
                Result.Ok(subjectJson(plan, plan.queue.last()))
            }
        }
    },
    planTool(
        "set_plan_subject_prefix",
        "Set the prefix of the card ids of a subject (2 to 10 letters or digits, starting with a letter; unique). " +
            "Cards without a number get one in the order they were created. Changing it renames every id of the " +
            "board; '' takes the ids away. Answers the subject.",
        schemaOf(Arg("subjectUid", STR, "The subject"), Arg("prefix", STR, "Such as PORT")),
        writes = true,
    ) { args ->
        decode<PlanSubjectPrefix>(args) { input ->
            changed(core.planning.setPrefix(input.subjectUid, input.prefix)) { plan ->
                plan.subject(input.subjectUid)?.let { Result.Ok(subjectJson(plan, it)) } ?: noSubject()
            }
        }
    },
    planTool(
        "rename_plan_subject",
        "Rename a subject of the plan.",
        schemaOf(Arg("subjectUid", STR, "The subject"), Arg("title", STR, "Its new name")),
        writes = true,
    ) { args ->
        decode<PlanSubjectRename>(args) { input ->
            changed(core.planning.renameSubject(input.subjectUid, input.title)) { plan ->
                plan.subject(input.subjectUid)?.let { Result.Ok(subjectJson(plan, it)) } ?: noSubject()
            }
        }
    },
)

private fun McpToolKit.planLinkTools(): List<McpTool> = listOf(
    planTool(
        "set_plan_subject_workspace",
        "Link a subject of the plan to a workspace, so its board leads there; workspaceId null takes the link away. " +
            "Answers the subject.",
        schemaOf(
            Arg("subjectUid", STR, "The subject"),
            Arg(
                "workspaceId",
                INT,
                "The workspace (see list_workspaces), or null",
                true,
                JsonObject(
                    mapOf("type" to JsonArray(listOf(JsonPrimitive("integer"), JsonPrimitive("null")))),
                ),
            ),
        ),
        writes = true,
    ) { args -> decode<PlanSubjectWorkspace>(args) { linkWorkspace(it) } },
)

private fun McpToolKit.planLaneTools(): List<McpTool> = listOf(
    planTool(
        "archive_plan_subject",
        "Archive a subject of the plan: it is marked as deleted, never removed. Its tasks stay with it. Bring it " +
            "back with restore_plan_subject, using the uid answered here.",
        schemaOf(Arg("subjectUid", STR, "The subject")),
        writes = true,
    ) { args ->
        decode<PlanSubjectRef>(args) { input ->
            changed(core.planning.deleteSubject(input.subjectUid)) {
                Result.Ok(buildJsonObject { put("archivedSubjectUid", input.subjectUid) })
            }
        }
    },
    planTool(
        "restore_plan_subject",
        "Bring an archived subject back, as a copy with a new uid at the end of the queue (its columns, tasks, " +
            "markers and tags come along; the archived one stays archived, so that other devices agree).",
        schemaOf(Arg("subjectUid", STR, "The archived subject")),
        writes = true,
    ) { args ->
        decode<PlanSubjectRef>(args) { input ->
            val restored = core.planning.restoreSubject(input.subjectUid)
            changed(restored.map { it.plan }) { plan ->
                val uid = (restored as Result.Ok).data.uid
                plan.subject(uid)?.let { Result.Ok(subjectJson(plan, it)) } ?: noSubject()
            }
        }
    },
    planTool(
        "create_plan_lane",
        "Add a column to the board of a subject, at the end. 'state' is what the column means: todo, doing or done.",
        schemaOf(
            Arg("title", STR, "Its name"),
            Arg("state", STR, "todo, doing or done"),
            *SUBJECT_ARGS,
        ),
        writes = true,
    ) { args ->
        decode<PlanLaneNew>(args) { input ->
            val state = laneState(input.state) ?: return@decode invalid("state must be todo, doing or done.")
            withSubject(input.subjectUid, input.subject) { subject ->
                changed(core.planning.addLane(subject.uid, input.title, state)) { plan ->
                    plan.subject(subject.uid)?.let { Result.Ok(subjectJson(plan, it)) } ?: noSubject()
                }
            }
        }
    },
)

private fun McpToolKit.planCreateTools(): List<McpTool> = listOf(
    planTool(
        "create_plan_task",
        "Create a task on the board of a subject. The column is chosen by name ('lane') or by state, default the " +
            "first todo column. 'markers' are names (Teoria, Questões). parentUid makes it a subtask. Answers the " +
            "task created, with its uid.",
        schemaOf(
            Arg("title", STR, "The title"),
            *SUBJECT_ARGS,
            Arg("lane", STR, "Column name (default: the first todo column)", false),
            Arg("state", STR, "Column state todo, doing or done, when no name is given", false),
            *TASK_FIELDS,
            Arg("parentUid", STR, "The task it is a subtask of (one level only)", false),
            *PLACE_ARGS,
        ),
        writes = true,
    ) { args -> decode<NewPlanTask>(args) { createTask(it) } },
    planTool(
        "create_plan_tasks",
        "Create several tasks at once, all or none, in the order given (up to 50). 'tasks' is a list of objects with " +
            "title and optionally description, dueDate, markers, tags, parentUid, lane and state; the top level " +
            "lane, state, subject and place apply to the whole batch. Answers the tasks created, in order.",
        schemaOf(
            Arg("tasks", ARR, "The tasks, in order", true, LIST_OF_OBJECTS),
            *SUBJECT_ARGS,
            Arg("lane", STR, "Column name for the tasks that do not name one", false),
            Arg("state", STR, "Column state for the tasks that do not name a column", false),
            *PLACE_ARGS,
        ),
        writes = true,
    ) { args -> decode<NewPlanTasks>(args) { createTasks(it) } },
)

private fun McpToolKit.planChangeTools(): List<McpTool> = listOf(
    planTool(
        "update_plan_task",
        "Change a task: only the fields you give change. dueDate '' clears the date; markers and tags, when given, " +
            "are the whole new list. Answers the task as it is now.",
        schemaOf(
            Arg("taskUid", STR, "The task"),
            Arg("title", STR, "The new title", false),
            *TASK_FIELDS,
        ),
        writes = true,
    ) { args -> decode<PlanTaskChange>(args) { updateTask(it) } },
    planTool(
        "add_plan_task_links",
        "Link things to a task: each link is written at the end of its description, where the person can open it. " +
            "Use this instead of writing the name of a file. Answers the task as it is now.",
        schemaOf(
            Arg("taskUid", STR, "The task"),
            Arg(
                "links",
                ARR,
                "Each a 'ref' from search_link_targets, or material:<workspaceId>:<materialId> (see list_materials)",
                true,
                LIST_OF_TEXT,
            ),
            Arg("page", INT, "Page of a book or PDF material the link opens; only with a single link", false),
        ),
        writes = true,
    ) { args -> decode<LinksAdded>(args) { addLinks(it) } },
    planTool(
        "reorder_plan_tasks",
        "Give tasks of one column a new order: they take, in the order given, the places the same tasks had, and " +
            "the others stay where they are. Answers the tasks of the column in order.",
        schemaOf(
            Arg("taskUids", ARR, "The tasks, in the new order", true, LIST_OF_TEXT),
            Arg("laneUid", STR, "The column (default: the one of the first task)", false),
        ),
        writes = true,
    ) { args -> decode<PlanReorder>(args) { reorder(it) } },
    planTool(
        "complete_plan_task",
        "Move a task to the end of the first done column of its subject.",
        schemaOf(Arg("taskUid", STR, "The task")),
        writes = true,
    ) { args -> decode<PlanTaskRef>(args) { complete(it) } },
)

private fun McpToolKit.planArchiveTools(): List<McpTool> = listOf(
    planTool(
        "archive_plan_task",
        "Archive a task and its subtasks: they are marked as deleted, never removed. Answers their uids; " +
            "restore_plan_task takes the uid of the task.",
        schemaOf(Arg("taskUid", STR, "The task")),
        writes = true,
    ) { args ->
        decode<PlanTaskRef>(args) { ref ->
            loaded { plan ->
                val task = plan.findTask(ref.taskUid) ?: return@loaded noTask()
                val subtasks = plan.subtasksOf(task).map { it.uid }
                changed(core.planning.archiveTask(ref.taskUid)) {
                    Result.Ok(
                        buildJsonObject {
                            put("archivedTaskUid", ref.taskUid)
                            put("archivedSubtaskUids", JsonArray(subtasks.map { JsonPrimitive(it) }))
                        },
                    )
                }
            }
        }
    },
    planTool(
        "restore_plan_task",
        "Bring an archived task back, as a copy with a new uid at the end of its column (markers, tags and archived " +
            "subtasks come along; the archived one stays archived, so that other devices agree). Answers the copy.",
        schemaOf(Arg("taskUid", STR, "The archived task")),
        writes = true,
    ) { args ->
        decode<PlanTaskRef>(args) { ref ->
            val restored = core.planning.restoreTask(ref.taskUid)
            changed(restored.map { it.plan }) { plan ->
                val uid = (restored as Result.Ok).data.uid
                val task = plan.findTask(uid) ?: return@changed noTask()
                Result.Ok(
                    JsonObject(
                        plan.taskJson(task) + ("restoredFrom" to JsonPrimitive(ref.taskUid)) +
                            ("subtasks" to JsonArray(plan.subtasksOf(task).map { plan.taskJson(it) })),
                    ),
                )
            }
        }
    },
)
