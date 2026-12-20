/*
 * Filename: McpWriteTools.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.contract.AuthoredOrigin
import com.luk3rr.mind.core.contract.CreateItemInput
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.MakeCardInput
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.StudyRateInput
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.ingestion.MaterialFile
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.serializer

internal fun McpToolKit.writeTools(): List<McpTool> = listOf(
    create(),
    tool<StudyRateInput, com.luk3rr.mind.core.contract.EmptyOutput>(
        "study_rate",
        "Rate a card after studying it: 1 Again, 2 Hard, 3 Good, 4 Easy. Moves its schedule.",
        schemaOf(WORKSPACE, Arg("itemId", INT, "The card"), Arg("rating", INT, "1 to 4")),
        writes = true,
    ) { core.study.rate(it) },
    tool<MakeCardInput, com.luk3rr.mind.core.contract.CardCreated>(
        "notebook_make_card",
        "Make (once) the card that revisits a question answered wrongly.",
        schemaOf(WORKSPACE, Arg("questionId", INT, "The question")),
        writes = true,
    ) { core.notebook.makeCard(it) },
    tool<UrlImport, com.luk3rr.mind.core.contract.MaterialView>(
        "import_material_url",
        "Import a web page as a study material. Its reading goes on in the background.",
        schemaOf(WORKSPACE, Arg("url", STR, "An http or https address")),
        writes = true,
    ) { input -> core.materials.importUrl(input.workspaceId, input.url) },
    tool<TextImport, com.luk3rr.mind.core.contract.MaterialImportOutput>(
        "import_material_text",
        "Import a text as a study material. The name decides the format: .md or .txt (.txt when missing).",
        schemaOf(
            WORKSPACE,
            Arg("name", STR, "The file name of the material"),
            Arg("text", STR, "The text itself"),
        ),
        writes = true,
    ) { input -> importText(input) },
)

private fun McpToolKit.create(): McpTool = McpTool(
    "create_item",
    "Create a card or a question by hand. 'draft' is {\"kind\":\"card\",\"subtype\":\"qa|cloze|compare|true_false\"," +
        "\"front\":...,\"back\":...} or {\"kind\":\"question\",\"subtype\":...,\"statement\":...,\"options\":" +
        "[{\"key\":\"A\",\"text\":...,\"why\":...}],\"answer\":\"A\",\"explanation\":...}. Always stored as manual.",
    schemaOf(
        WORKSPACE,
        Arg("draft", OBJ, "The card or question, as above"),
        Arg("topic", STR, "Its topic", false),
    ),
    writes = true,
    preview = { args ->
        if ("origin" in args || "source" in args) {
            invalid("origin and source are set by the server")
        } else {
            val withOrigin = JsonObject(args + ("origin" to JsonPrimitive(AuthoredOrigin.MANUAL.name.lowercase())))
            when (val input = decodeInput<CreateItemInput>(withOrigin)) {
                is Result.Fail -> input
                is Result.Ok -> opened(input.data.workspaceId) { Result.Ok(wouldWrite("create_item", args)) }
            }
        }
    },
) { args ->
    if ("origin" in args || "source" in args) return@McpTool invalid("origin and source are set by the server")
    val withOrigin = JsonObject(args + ("origin" to JsonPrimitive(AuthoredOrigin.MANUAL.name.lowercase())))
    when (val input = decodeInput<CreateItemInput>(withOrigin)) {
        is Result.Fail -> input

        is Result.Ok -> opened(input.data.workspaceId) {
            core.authoring.create(input.data).map {
                json.encodeToJsonElement(com.luk3rr.mind.core.contract.CreatedItem.serializer(), it)
            }
        }
    }
}

private suspend fun McpToolKit.importText(
    input: TextImport,
): Result<com.luk3rr.mind.core.contract.MaterialImportOutput> {
    if (input.text.length > MAX_IMPORT_TEXT) return fail(ErrorCode.VALIDATION_ERROR, "The text is too long.")
    val named = if (input.name.endsWith(".md") || input.name.endsWith(".txt")) input.name else "${input.name}.txt"
    return core.materials.importFiles(input.workspaceId, listOf(MaterialFile(named, input.text.encodeToByteArray())))
}
