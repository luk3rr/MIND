/*
 * Filename: McpToolbox.kt
 * Created on: December 20, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.mcp

import com.luk3rr.mind.core.CoreApi
import kotlinx.serialization.json.JsonElement

/**
 * The tools of the MCP server over the core. This list is closed on purpose: nothing here deletes data (archiving and
 * taking a tag away only mark), synchronizes,
 * makes or restores a backup, generates with the model (it spends money), writes a file of the computer
 * (it only reads the ones it imports, see [ImportFiles]) or reads the
 * settings of the provider (decision M-25). A new tool is a new line in one of the lists and one in the test of the
 * list.
 */
class McpToolbox(private val core: CoreApi, files: ImportFiles? = null) {
    private val kit = McpToolKit(core)

    val tools: List<McpTool> =
        kit.workspaceReadTools() + kit.collectionReadTools() +
            kit.readTools() + kit.studyTools() + kit.planReadTools() + kit.linkReadTools() +
            kit.writeTools() +
            kit.planWriteTools() + kit.workspaceWriteTools() + kit.materialTagTools() +
            kit.importTools(files) +
            kit.materialListTools() + kit.materialRenameTools() + kit.materialMoveTools(files) + kit.topicTools() +
            kit.itemTools() +
            kit.planTagReadTools() + kit.planHistoryTools() + kit.collectionWriteTools() + kit.readingTools() +
            kit.paceTools() + kit.studyTimeTools() + kit.reviewMetricsTools()

    /** The versions of the databases, for `server_info`. */
    fun schemaVersions(): Map<String, String> = core.schemaVersions

    /** The text the client gets for a call: the answer as JSON, cut when it would flood the model. */
    fun render(element: JsonElement): String = kit.render(element)
}
