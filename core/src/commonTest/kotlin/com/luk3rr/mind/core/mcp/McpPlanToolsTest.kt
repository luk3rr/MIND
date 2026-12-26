/*
 * Filename: McpPlanToolsTest.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.data
import com.luk3rr.mind.core.planning.Planning
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val NOW = 1_700_000_000_000L

/** The tools of the MCP server that read and change the study plan, over the real use cases of the planning. */
@Suppress("TooManyFunctions") // one test per behaviour
class McpPlanToolsTest {
    private val planning = Planning()
    private val log = mutableListOf<McpLogEntry>()
    private var readOnly = false
    private var server = McpServer(McpToolbox(planning.core), "1.0.0", { readOnly }, { log += it }, { NOW })

    private suspend fun call(tool: String, arguments: String = "{}"): JsonObject = Json.parseToJsonElement(
        server.handle(
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$tool","arguments":$arguments}}""",
        )!!,
    ).jsonObject["result"]!!.jsonObject

    private fun JsonObject.text() = this["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

    private fun JsonObject.failed() = this["isError"]!!.jsonPrimitive.boolean

    private suspend fun ok(tool: String, arguments: String = "{}"): JsonObject {
        val answer = call(tool, arguments)
        assertFalse(answer.failed(), answer.text())
        return Json.parseToJsonElement(answer.text()).jsonObject
    }

    private fun JsonElement.titles() = jsonArray.map { it.jsonObject["title"]!!.jsonPrimitive.content }

    private suspend fun titlesOf(lane: String? = null): List<String> {
        val arguments = lane?.let { """{"lane":"$it"}""" } ?: "{}"
        return ok("list_plan_tasks", arguments)["tasks"]!!.titles()
    }

    private suspend fun subject(): String {
        planning.queueOf("Português")
        return ok("list_plan_subjects")["subjects"]!!.jsonArray.single().jsonObject["uid"]!!.jsonPrimitive.content
    }

    private fun JsonObject.uid() = this["uid"]!!.jsonPrimitive.content

    @Test
    fun theStudyPlanAnswersTheSubjectsInOrderAndTheCurrentOne() = runTest {
        planning.queueOf("Álgebra", "Biologia")
        val plan = ok("study_plan")
        assertEquals(listOf("Álgebra", "Biologia"), plan["subjects"]!!.titles())
        assertEquals("Álgebra", plan["current"]!!.jsonObject["title"]!!.jsonPrimitive.content)
        assertEquals("Biologia", plan["next"]!!.jsonObject["title"]!!.jsonPrimitive.content)
    }

    @Test
    fun theSubjectsListHasTheColumnsWithTheirCountsAndLeavesOutTheDeleted() = runTest {
        planning.queueOf("Português", "Matemática")
        val first = ok("list_plan_subjects")["subjects"]!!.jsonArray.first().jsonObject
        ok("create_plan_task", """{"subjectUid":"${first.uid()}","title":"um"}""")
        ok("archive_plan_subject", """{"subjectUid":"${first.uid()}"}""")
        val listed = ok("list_plan_subjects")
        assertEquals(listOf("Matemática"), listed["subjects"]!!.titles())
        val lanes = listed["subjects"]!!.jsonArray.single().jsonObject["lanes"]!!.jsonArray
        assertEquals(listOf("A fazer", "Fazendo", "Feito"), lanes.map { it.jsonObject["name"]!!.jsonPrimitive.content })
        assertEquals(listOf("todo", "doing", "done"), lanes.map { it.jsonObject["state"]!!.jsonPrimitive.content })
        assertTrue(lanes.all { it.jsonObject["taskCount"]!!.jsonPrimitive.int == 0 })
    }

    @Test
    fun aTaskIsCreatedInTheFirstTodoColumnWithItsDetailsAndAnswersWhatWasCreated() = runTest {
        val subject = subject()
        planning.api.addMarker("Teoria").data()
        val made = ok(
            "create_plan_task",
            """{"subjectUid":"$subject","title":"Ler capítulo","description":"linha 1\nlinha 2","dueDate":"2026-03-20",
                |"markers":["teoria"],"tags":["#leitura"]}
            """.trimMargin().replace("\n", " ").replace("linha 1 linha 2", "linha 1\\nlinha 2"),
        )["task"]!!.jsonObject
        assertEquals("A fazer", made["lane"]!!.jsonPrimitive.content)
        assertEquals("todo", made["state"]!!.jsonPrimitive.content)
        assertEquals(1, made["position"]!!.jsonPrimitive.int)
        assertEquals("linha 1\nlinha 2", made["description"]!!.jsonPrimitive.content)
        assertEquals("2026-03-20", made["dueDate"]!!.jsonPrimitive.content)
        assertEquals(listOf("Teoria"), made["markers"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("leitura"), made["tags"]!!.jsonArray.map { it.jsonPrimitive.content })
        val again = ok("get_plan_task", """{"taskUid":"${made.uid()}"}""")
        assertEquals(made.uid(), again.uid())
    }

    @Test
    fun anUnknownMarkerOrColumnIsRefusedWithWhatThereIs() = runTest {
        val subject = subject()
        val marker = call("create_plan_task", """{"subjectUid":"$subject","title":"x","markers":["Nada"]}""")
        assertTrue(marker.failed() && "Unknown marker 'Nada'" in marker.text(), marker.text())
        val lane = call("create_plan_task", """{"subjectUid":"$subject","title":"x","lane":"Inexistente"}""")
        assertTrue(lane.failed() && "A fazer" in lane.text(), lane.text())
        val noSubject = call("create_plan_task", """{"title":"x"}""")
        assertTrue(noSubject.failed() && "subject" in noSubject.text(), noSubject.text())
        assertTrue(titlesOf().isEmpty())
    }

    @Test
    fun aBatchKeepsTheOrderGivenAndIsAllOrNothing() = runTest {
        val subject = subject()
        val titles = (1..15).map { "tarefa $it" }
        val items = titles.joinToString(",") { """{"title":"$it"}""" }
        val made = ok("create_plan_tasks", """{"subjectUid":"$subject","tasks":[$items]}""")
        assertEquals(titles, made["tasks"]!!.titles())
        assertEquals((1..15).toList(), made["tasks"]!!.jsonArray.map { it.jsonObject["position"]!!.jsonPrimitive.int })
        val bad =
            call(
                "create_plan_tasks",
                """{"subjectUid":"$subject","tasks":[{"title":"boa"},{"title":"ruim","dueDate":"2026-99-99"}]}""",
            )
        assertTrue(bad.failed())
        assertEquals(titles, titlesOf())
    }

    @Test
    fun updatingChangesOnlyWhatIsGivenAndAnEmptyDateClearsIt() = runTest {
        val subject = subject()
        val task = ok(
            "create_plan_task",
            """{"subjectUid":"$subject","title":"a","description":"d","dueDate":"2026-03-20","tags":["x"]}""",
        )["task"]!!.jsonObject.uid()
        val renamed = ok("update_plan_task", """{"taskUid":"$task","title":"b"}""")["task"]!!.jsonObject
        assertEquals("b", renamed["title"]!!.jsonPrimitive.content)
        assertEquals("d", renamed["description"]!!.jsonPrimitive.content)
        assertEquals("2026-03-20", renamed["dueDate"]!!.jsonPrimitive.content)
        val cleared = ok("update_plan_task", """{"taskUid":"$task","dueDate":"","tags":[]}""")["task"]!!.jsonObject
        assertEquals("null", cleared["dueDate"].toString())
        assertTrue(cleared["tags"]!!.jsonArray.isEmpty())
        assertEquals("b", cleared["title"]!!.jsonPrimitive.content)
    }

    @Test
    fun aTaskMovesByColumnNameOrStateAndByPlaceAndCompletes() = runTest {
        val subject = subject()
        val batch =
            ok("create_plan_tasks", """{"subjectUid":"$subject","tasks":[{"title":"a"},{"title":"b"},{"title":"c"}]}""")
        val (a, b, c) = batch["tasks"]!!.jsonArray.map { it.jsonObject.uid() }
        val moved = ok("move_plan_task", """{"taskUid":"$a","lane":"Fazendo"}""")["task"]!!.jsonObject
        assertEquals("doing", moved["state"]!!.jsonPrimitive.content)
        assertEquals(listOf("b", "c"), titlesOf("A fazer"))
        ok("move_plan_task", """{"taskUid":"$c","position":"start"}""")
        assertEquals(listOf("c", "b"), titlesOf("A fazer"))
        ok("move_plan_task", """{"taskUid":"$c","afterTaskUid":"$b"}""")
        assertEquals(listOf("b", "c"), titlesOf("A fazer"))
        val done = ok("complete_plan_task", """{"taskUid":"$b"}""")["task"]!!.jsonObject
        assertEquals("done", done["state"]!!.jsonPrimitive.content)
        assertEquals(listOf("b"), titlesOf("Feito"))
        assertTrue(call("move_plan_task", """{"taskUid":"$a"}""").failed())
        ok("move_plan_task", """{"taskUid":"$a","state":"done"}""")
        assertEquals(listOf("b", "a"), titlesOf("Feito"))
    }

    @Test
    fun reorderingPutsTheListedTasksInTheNewOrder() = runTest {
        val subject = subject()
        val batch =
            ok(
                "create_plan_tasks",
                """{"subjectUid":"$subject","tasks":[{"title":"a"},{"title":"b"},{"title":"c"},{"title":"d"}]}""",
            )
        val uids = batch["tasks"]!!.jsonArray.map { it.jsonObject.uid() }
        val order = listOf(uids[3], uids[1], uids[2], uids[0]).joinToString(",") { "\"$it\"" }
        val answer = ok("reorder_plan_tasks", """{"taskUids":[$order]}""")
        assertEquals(listOf("d", "b", "c", "a"), answer["tasks"]!!.titles())
        assertEquals(listOf("d", "b", "c", "a"), titlesOf())
    }

    @Test
    fun archivingAndRestoringATaskGivesACopyAndKeepsTheOldOneArchived() = runTest {
        val subject = subject()
        val parent = ok("create_plan_task", """{"subjectUid":"$subject","title":"pai"}""")["task"]!!.jsonObject.uid()
        ok("create_plan_task", """{"subjectUid":"$subject","title":"filha","parentUid":"$parent"}""")
        val archived = ok("archive_plan_task", """{"taskUid":"$parent"}""")
        assertEquals(parent, archived["archivedTaskUid"]!!.jsonPrimitive.content)
        assertEquals(1, archived["archivedSubtaskUids"]!!.jsonArray.size)
        assertTrue(titlesOf().isEmpty())
        assertTrue(call("get_plan_task", """{"taskUid":"$parent"}""").failed())
        val restored = ok("restore_plan_task", """{"taskUid":"$parent"}""")
        assertNotEquals(parent, restored.uid())
        assertEquals(parent, restored["restoredFrom"]!!.jsonPrimitive.content)
        assertEquals(listOf("filha"), restored["subtasks"]!!.titles())
        assertEquals(listOf("pai", "filha"), titlesOf())
        assertTrue(call("restore_plan_task", """{"taskUid":"${restored.uid()}"}""").failed())
    }

    @Test
    fun theTasksListFiltersByColumnMarkerTagDueAndSubtasks() = runTest {
        val subject = subject()
        planning.api.addMarker("Questões").data()
        val parent = ok(
            "create_plan_task",
            """{"subjectUid":"$subject","title":"pai","dueDate":"2026-03-10","markers":["Questões"],"tags":["a"]}""",
        )["task"]!!.jsonObject.uid()
        ok(
            "create_plan_task",
            """{"subject":"português","title":"filha","parentUid":"$parent","dueDate":"2026-03-30"}""",
        )
        ok("create_plan_task", """{"subjectUid":"$subject","title":"outra","state":"doing"}""")
        assertEquals(listOf("pai"), ok("list_plan_tasks", """{"marker":"questões"}""")["tasks"]!!.titles())
        assertEquals(listOf("pai"), ok("list_plan_tasks", """{"tag":"A"}""")["tasks"]!!.titles())
        assertEquals(listOf("outra"), ok("list_plan_tasks", """{"state":"doing"}""")["tasks"]!!.titles())
        assertEquals(listOf("pai", "filha"), ok("list_plan_tasks", """{"dueFrom":"2026-03-01"}""")["tasks"]!!.titles())
        assertEquals(listOf("pai"), ok("list_plan_tasks", """{"dueTo":"2026-03-15"}""")["tasks"]!!.titles())
        assertEquals(listOf("pai", "outra"), ok("list_plan_tasks", """{"includeSubtasks":false}""")["tasks"]!!.titles())
        assertEquals(listOf("filha"), ok("list_plan_tasks", """{"parentUid":"$parent"}""")["tasks"]!!.titles())
        val page = ok("list_plan_tasks", """{"limit":1,"offset":1}""")
        assertEquals(3, page["total"]!!.jsonPrimitive.int)
        assertEquals(1, page["tasks"]!!.jsonArray.size)
    }

    @Test
    fun aCardIsNamedByItsIdWhereverItsUidIsAsked() = runTest {
        val subject = subject()
        ok("create_plan_task", """{"subjectUid":"$subject","title":"pai"}""")
        val set = ok("set_plan_subject_prefix", """{"subjectUid":"$subject","prefix":"port"}""")
        assertEquals("PORT", set["prefix"]!!.jsonPrimitive.content)

        val child = ok("create_plan_task", """{"subjectUid":"$subject","title":"filha","parentUid":"PORT-1"}""")
        assertEquals("PORT-2", child["task"]!!.jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("pai", ok("get_plan_task", """{"taskUid":"port-1"}""")["title"]!!.jsonPrimitive.content)
        ok("move_plan_task", """{"taskUid":"PORT-2","state":"doing"}""")
        assertEquals(listOf("filha"), ok("list_plan_tasks", """{"state":"doing"}""")["tasks"]!!.titles())
        assertEquals(listOf("pai", "filha"), ok("list_plan_tasks", """{"prefix":"port"}""")["tasks"]!!.titles())
        assertEquals(emptyList(), ok("list_plan_tasks", """{"prefix":"ECON"}""")["tasks"]!!.titles())
        ok("archive_plan_task", """{"taskUid":"PORT-1"}""")
        assertTrue(call("get_plan_task", """{"taskUid":"PORT-1"}""").failed())
        val back = ok("restore_plan_task", """{"taskUid":"PORT-1"}""")
        assertEquals("PORT-1", back["id"]!!.jsonPrimitive.content)
    }

    @Test
    fun subjectsCanBeCreatedRenamedArchivedRestoredAndGetAnExtraColumn() = runTest {
        val created = ok("create_plan_subject", """{"title":"Direito"}""")
        assertEquals("Direito", created["title"]!!.jsonPrimitive.content)
        val uid = created.uid()
        assertEquals(
            "Direito Civil",
            ok(
                "rename_plan_subject",
                """{"subjectUid":"$uid","title":"Direito Civil"}""",
            )["title"]!!.jsonPrimitive.content,
        )
        val lanes = ok(
            "create_plan_lane",
            """{"subjectUid":"$uid","title":"Revisar","state":"doing"}""",
        )["lanes"]!!.jsonArray
        assertEquals("Revisar", lanes.last().jsonObject["name"]!!.jsonPrimitive.content)
        assertTrue(call("create_plan_lane", """{"subjectUid":"$uid","title":"x","state":"later"}""").failed())
        ok("create_plan_task", """{"subjectUid":"$uid","title":"t"}""")
        ok("archive_plan_subject", """{"subjectUid":"$uid"}""")
        assertTrue(ok("list_plan_subjects")["subjects"]!!.jsonArray.isEmpty())
        val back = ok("restore_plan_subject", """{"subjectUid":"$uid"}""")
        assertNotEquals(uid, back.uid())
        assertEquals("Direito Civil", back["title"]!!.jsonPrimitive.content)
        assertEquals(listOf("t"), titlesOf())
    }

    @Test
    fun aDryRunOfAPlanWriteAnswersWhatWouldHappenAndSavesNothing() = runTest {
        val subject = subject()
        ok("create_plan_task", """{"subjectUid":"$subject","title":"a"}""")
        val dry =
            ok("create_plan_tasks", """{"subjectUid":"$subject","tasks":[{"title":"b"},{"title":"c"}],"dryRun":true}""")
        assertTrue(dry["dryRun"]!!.jsonPrimitive.boolean)
        assertEquals(listOf("b", "c"), dry["wouldReturn"]!!.jsonObject["tasks"]!!.titles())
        assertEquals(listOf("a"), titlesOf())
        val refused = call("create_plan_tasks", """{"subjectUid":"$subject","tasks":[{"title":" "}],"dryRun":true}""")
        assertTrue(refused.failed())
        assertEquals("ok (dry run)", log.first { it.outcome.startsWith("ok (dry") }.outcome)
    }

    @Test
    fun aWriteWithAKeyIsNotRepeated() = runTest {
        val subject = subject()
        val call = """{"subjectUid":"$subject","title":"uma só","idempotencyKey":"abc"}"""
        val first = ok("create_plan_task", call)
        val second = ok("create_plan_task", call)
        assertEquals(first, second)
        assertEquals(listOf("uma só"), titlesOf())
    }

    @Test
    fun readOnlyModeHidesAndRefusesThePlanWrites() = runTest {
        val subject = subject()
        readOnly = true
        val names = server.visibleTools().map { it.name }
        assertTrue("list_plan_tasks" in names && "get_plan_task" in names)
        assertTrue(names.none { it.startsWith("create_plan") || "archive" in it || it == "move_plan_task" })
        assertTrue(call("create_plan_task", """{"subjectUid":"$subject","title":"x"}""").failed())
        readOnly = false
        assertTrue(titlesOf().isEmpty())
    }
}
