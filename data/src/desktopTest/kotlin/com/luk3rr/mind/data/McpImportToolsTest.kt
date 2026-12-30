/*
 * Filename: McpImportToolsTest.kt
 * Created on: December 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.mcp.McpServer
import com.luk3rr.mind.core.mcp.McpToolbox
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 1_773_154_800_000L

/** The MCP client imports files of this computer, from the path it gives. */
@Suppress("TooManyFunctions") // one test per behaviour, and the calls they share
class McpImportToolsTest {
    private val root = scratchFolder("mind-mcp-import")
    private val disk = scratchFolder("mind-mcp-import-disk").canonicalFile
    private val folder = File(disk, "estudos").apply { mkdirs() }
    private val elsewhere = File(disk, "outra").apply { mkdirs() }
    private val core = runBlocking { MindCore.open(root.absolutePath, { NOW }, { 0 }) }
    private val toolbox = McpToolbox(core, DiskImportFiles())
    private val server = McpServer(toolbox, "1.0.0", { false }, {}, { NOW })
    private var workspace = 0

    @BeforeTest
    fun start() = runBlocking {
        core.dataFolder.start()
        workspace = call("create_workspace", """{"name":"Fictício"}""")["id"]!!.jsonPrimitive.int
    }

    @AfterTest
    fun remove() {
        (core as AutoCloseable).close()
        root.deleteRecursively()
        disk.deleteRecursively()
    }

    private suspend fun answer(tool: String, arguments: String): Pair<Boolean, String> {
        val request = """{"jsonrpc":"2.0","id":1,"method":"tools/call",""" +
            """"params":{"name":"$tool","arguments":$arguments}}"""
        val result = Json.parseToJsonElement(server.handle(request)!!).jsonObject["result"]!!.jsonObject
        val text = result["content"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        return result["isError"]!!.jsonPrimitive.boolean to text
    }

    private suspend fun call(tool: String, arguments: String): JsonObject {
        val (failed, text) = answer(tool, arguments)
        assertTrue(!failed, text)
        return Json.parseToJsonElement(text).jsonObject
    }

    private suspend fun refused(tool: String, arguments: String): String {
        val (failed, text) = answer(tool, arguments)
        assertTrue(failed, text)
        return text
    }

    private fun file(folder: File, name: String, text: String = "A célula é a unidade básica da vida ($name).") =
        File(folder, name).apply {
            parentFile.mkdirs()
            writeText(text)
        }

    /** A path as a JSON text: the separators of Windows would otherwise break the request. */
    private fun quoted(path: String) = JsonPrimitive(path).toString()

    private suspend fun importFile(path: String, more: String = "") =
        call("import_material_file", """{"workspaceId":$workspace,"path":${quoted(path)}$more}""")

    private suspend fun refusedFile(path: String) =
        refused("import_material_file", """{"workspaceId":$workspace,"path":${quoted(path)}}""")

    private suspend fun materials(): List<MaterialView> {
        core.openWorkspace(workspace)
        return (core.library.list(WorkspaceOnlyInput(workspace)) as Result.Ok).data.materials.sortedBy { it.id }
    }

    private fun JsonObject.of(name: String) = this[name]!!.jsonPrimitive.content

    private fun JsonObject.list(name: String) = this[name]!!.jsonArray.map { it.jsonObject }

    @Test
    fun aFileOfAnAllowedFolderBecomesAMaterialWithItsTitleAndTags() = runBlocking {
        val path = file(folder, "apostila.md").path

        val dry = importFile(path, ""","title":"Português","tags":["banca"],"dryRun":true""")
        assertEquals(true, dry["dryRun"]!!.jsonPrimitive.boolean)
        assertTrue(materials().isEmpty())

        val done = importFile(path, ""","title":"Português","tags":["banca"]""")
        core.materials.awaitJobs()

        assertEquals("Português", done["material"]!!.jsonObject.of("title"))
        assertEquals("""["BANCA"]""", done["material"]!!.jsonObject["tags"].toString())
        assertEquals(listOf("Português"), materials().map { it.title })
        assertEquals("indexed", materials().single().status)
    }

    @Test
    fun theSameContentIsNotImportedTwiceAndTheAnswerNamesTheMaterial() = runBlocking {
        val first = importFile(file(folder, "um.md", "mesmo texto").path)["material"]!!.jsonObject
        core.materials.awaitJobs()

        val again = importFile(file(folder, "copia.md", "mesmo texto").path, ""","tags":["nova"]""")

        assertEquals(true, again["duplicate"]!!.jsonPrimitive.boolean)
        assertEquals(first.of("id"), again["material"]!!.jsonObject.of("id"))
        assertEquals(listOf(emptyList()), materials().map { it.tags })
    }

    @Test
    fun aRepeatedIdempotencyKeyImportsOnce() = runBlocking {
        val path = file(folder, "um.txt").path

        val first = importFile(path, ""","idempotencyKey":"k1"""")
        val again = importFile(path, ""","idempotencyKey":"k1"""")

        assertEquals(first, again)
        assertEquals(1, materials().size)
    }

    @Test
    fun aFileIsReadWhereverItIsAndALinkIsFollowedToWhatItNames() = runBlocking {
        val far = file(elsewhere, "longe.txt")
        Files.createSymbolicLink(File(folder, "atalho.txt").toPath(), far.toPath())
        Files.createSymbolicLink(File(folder, "disfarce.txt").toPath(), file(elsewhere, "dados.db").toPath())

        assertEquals("longe", importFile("${folder.path}/atalho.txt")["material"]!!.jsonObject.of("title"))
        val disguised = refusedFile("${folder.path}/disfarce.txt")
        assertTrue("only PDF" in disguised, disguised)
        listOf("estudos/a.txt", "${folder.path}/nao-existe.txt").forEach { path ->
            val why = refusedFile(path)
            assertTrue("path: " in why && "absolute path" in why, why)
        }
    }

    @Test
    fun otherKindsOfFileAreRefused() = runBlocking {
        val why = refusedFile(file(folder, "planilha.csv").path)

        assertTrue("only PDF" in why, why)
        val long = "x".repeat(300)
        val title = refused(
            "import_material_file",
            """{"workspaceId":$workspace,"path":${quoted(file(folder, "a.txt").path)},"title":"$long"}""",
        )
        assertTrue("title: " in title, title)
    }

    @Test
    fun aFolderIsImportedWithItsSubfoldersOnlyWhenAskedAndSaysWhatItLeftOut() = runBlocking {
        file(folder, "a.md", "primeiro")
        file(folder, "b.txt", "segundo")
        file(folder, "igual.txt", "primeiro")
        file(folder, "tabela.csv")
        file(folder, ".oculto.txt")
        file(File(folder, "sub"), "c.txt", "terceiro")
        val call = """"workspaceId":$workspace,"dir":${quoted(folder.path)},"tags":["lote"]"""

        val dry = call("import_materials_dir", """{$call,"dryRun":true}""")
        assertEquals(2, dry.list("materials").size)
        assertTrue(materials().isEmpty())

        val flat = call("import_materials_dir", "{$call}")
        core.materials.awaitJobs()
        assertEquals(listOf("a", "b"), flat.list("materials").map { it.of("title") })
        assertEquals(listOf(File(folder, "igual.txt").path), flat.list("duplicates").map { it.of("file") })
        assertEquals(listOf(File(folder, "tabela.csv").path), flat.list("errors").map { it.of("file") })

        val deep = call("import_materials_dir", """{$call,"recursive":true}""")
        assertEquals(listOf("c"), deep.list("materials").map { it.of("title") })
        assertEquals(listOf("a", "b", "c"), materials().map { it.title })
        assertEquals(listOf(listOf("LOTE")), materials().map { it.tags }.distinct())
    }

    @Test
    fun theFilesOfAFolderAreImportedInTheNaturalOrderOfTheirNames() {
        listOf("10. dez.txt", "1. um.txt", "2. dois.txt").forEach { file(folder, "numerados/$it") }
        val listed = DiskImportFiles().folder("${folder.path}/numerados", recursive = false) as Result.Ok
        assertEquals(listOf("1. um.txt", "2. dois.txt", "10. dez.txt"), listed.data.files.map { it.name })
    }
}
