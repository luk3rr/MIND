/*
 * Filename: importing/ImportService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.importing

import com.luk3rr.mind.core.IdSource
import com.luk3rr.mind.core.authoring.normalizeForQuote
import com.luk3rr.mind.core.authoring.payloadOf
import com.luk3rr.mind.core.contract.ErrorCode
import com.luk3rr.mind.core.contract.ImagePutInput
import com.luk3rr.mind.core.contract.ImageRef
import com.luk3rr.mind.core.contract.ImportOutcome
import com.luk3rr.mind.core.contract.ImportPreview
import com.luk3rr.mind.core.contract.ItemDraft
import com.luk3rr.mind.core.contract.PreviewRow
import com.luk3rr.mind.core.contract.PreviewTotals
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.RowPage
import com.luk3rr.mind.core.contract.RowStatus
import com.luk3rr.mind.core.contract.fail
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.images.ProbeFailure
import com.luk3rr.mind.core.images.probeImage
import com.luk3rr.mind.core.store.NewItem
import com.luk3rr.mind.core.store.WorkspaceStore
import com.luk3rr.mind.core.store.WritableWorkspaceStore
import com.luk3rr.mind.core.topics.cleanTopic
import com.luk3rr.mind.core.workspaces.TextNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** How long a preview waits for its confirmation, and how many wait at the same time. */
private const val PREVIEW_MINUTES = 15
private const val MS_PER_MINUTE = 60_000L
private const val MAX_PREVIEWS = 5

/** Rows of a preview that go to the screen in one answer. */
internal const val PREVIEW_PAGE = 500
private const val SHOWN_CHARS = 200
private const val COLUMN_PADDING = 4
private const val MIN_COLUMN_WIDTH = 18
private const val INSTRUCTIONS_WIDTH = 110

private class StoredRow(val shown: PreviewRow, val draft: ItemDraft?, val files: Map<String, List<String>>)

private class Stored(
    val workspaceId: Int,
    val fileName: String,
    val expiresAt: Long,
    val rows: List<StoredRow>,
    /** The `.zip` the rows came from, read again at the confirmation for its pictures. */
    val bundle: ByteArray?,
    /** The pictures already stored from the zip, by entry. */
    val refs: MutableMap<String, ImageRef> = mutableMapOf(),
)

private fun shown(text: String) = if (text.length > SHOWN_CHARS) text.substring(0, SHOWN_CHARS) + "…" else text

private fun errorRow(line: Int, text: String, problem: String) =
    StoredRow(PreviewRow(line, RowStatus.ERROR, shown(text), null, false, problem), null, emptyMap())

private fun ImportFailure.fail() = fail(code, message.orEmpty())

/**
 * Reads spreadsheets people send back: a file is read and checked into a preview that lives in memory; nothing
 * is stored until the preview is confirmed, and what is confirmed is what the core parsed, never what the screen
 * sends back.
 */
@Suppress("TooManyFunctions", "NestedBlockDepth", "LoopWithTooManyJumpStatements")
internal class ImportService(
    private val normalizer: TextNormalizer,
    private val nowMs: () -> Long,
    private val ids: IdSource,
    private val formats: ImportFormats,
    private val pictures: ImageService,
) {
    private val previews = LinkedHashMap<String, Stored>()

    private fun norm(text: String) = normalizeForQuote(text, normalizer)

    /** The template of a kind as the bytes of a file. */
    fun template(kind: ImportKind, format: TemplateFormat): ByteArray = if (format == TemplateFormat.CSV) {
        templateCsv(kind).encodeToByteArray()
    } else {
        val title = instructionsOf(kind).first()
        val lines = instructionsOf(kind).drop(1)
        val columns = columnsOf(kind)
        formats.writeXlsx(
            listOf(
                SheetToWrite(
                    if (kind == ImportKind.CARD) "Cartões" else "Questões",
                    listOf(columns) + examplesOf(kind),
                    columns.map { maxOf(it.length + COLUMN_PADDING, MIN_COLUMN_WIDTH) },
                ),
                SheetToWrite(
                    "Instruções",
                    listOf(listOf(title)) + lines.map {
                        listOf(it)
                    },
                    listOf(INSTRUCTIONS_WIDTH),
                ),
            ),
        )
    }

    suspend fun preview(
        store: WorkspaceStore,
        workspaceId: Int,
        kind: ImportKind,
        fileName: String,
        bytes: ByteArray,
    ): Result<ImportPreview> = try {
        Result.Ok(read(store, workspaceId, kind, fileName, bytes))
    } catch (failure: ImportFailure) {
        failure.fail()
    }

    private suspend fun read(
        store: WorkspaceStore,
        workspaceId: Int,
        kind: ImportKind,
        fileName: String,
        bytes: ByteArray,
    ): ImportPreview {
        val isBundle = fileName.lowercase().endsWith(".zip")
        val bundle = if (isBundle) openBundle(bytes, formats) else null
        try {
            val table = bundle?.table ?: readTable(fileName, bytes, formats).first
            val mapped = mapColumns(kind, table.header)
            if (mapped.missing.isNotEmpty()) {
                val which = if (kind == ImportKind.CARD) "cartões" else "questões"
                throw invalidFile(
                    "Colunas obrigatórias ausentes: ${mapped.missing.joinToString(", ")}. Baixe o template de $which.",
                )
            }
            val imageColumns = if (bundle != null) mapImageColumns(kind, table.header) else emptyMap()
            val existing = store.payloadsOfKind(kind.wire).map { payload ->
                val json = Json.parseToJsonElement(payload).jsonObject
                val key = if (kind == ImportKind.CARD) "front" else "statement"
                norm((json[key] as? JsonPrimitive)?.content.orEmpty())
            }.toSet()
            val known = store.topicList().map { it.name.lowercase() }.toMutableSet()
            return judgeRows(workspaceId, kind, fileName, bytes, table, mapped, imageColumns, bundle, existing, known)
        } finally {
            bundle?.close()
        }
    }

    @Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
    private fun judgeRows(
        workspaceId: Int,
        kind: ImportKind,
        fileName: String,
        bytes: ByteArray,
        table: Table,
        mapped: MappedColumns,
        imageColumns: Map<String, Int>,
        bundle: Bundle?,
        existing: Set<String>,
        known: MutableSet<String>,
    ): ImportPreview {
        val seen = HashMap<String, Int>()
        val newTopics = mutableListOf<String>()
        val rows = mutableListOf<StoredRow>()
        var valid = 0
        var errors = 0
        var duplicates = 0
        var missingImages = 0
        val usable = LinkedHashSet<String>()
        val judged = HashMap<String, String?>()
        val textColumn = mapped.columns[if (kind == ImportKind.CARD) "frente" else "enunciado"]
        for (line in table.rows) {
            val parsed = parseRow(kind, mapped.columns, line.cells, imageColumns, ::norm)
            val row = parsed.row
            if (row == null) {
                errors += 1
                rows +=
                    errorRow(
                        line.line,
                        textColumn?.let {
                            line.cells.getOrElse(it) { "" }
                        }.orEmpty().trim(),
                        checkNotNull(parsed.problem),
                    )
                continue
            }
            val draft = row.draft
            val text = draftText(draft)
            val files = LinkedHashMap<String, MutableList<String>>()
            val warnings = mutableListOf<String>()
            if (bundle != null) {
                for ((field, names) in row.imageNames) {
                    for (name in names) {
                        val outcome = judge(bundle, name, judged)
                        if (outcome.problem != null) {
                            warnings += outcome.problem
                            missingImages += 1
                        } else {
                            files.getOrPut(field) { mutableListOf() } += checkNotNull(outcome.entry)
                            usable += checkNotNull(outcome.entry)
                        }
                    }
                }
            }
            // With the pictures that were found, a field that is only a picture must still have one.
            val empty = problemWith(draft, files.keys, ::norm)
            if (empty != null) {
                errors += 1
                rows += errorRow(line.line, text, (listOf(empty) + warnings).joinToString(" "))
                continue
            }
            val key = norm(text)
            val earlier = seen[key]
            val repeated = earlier != null || key in existing
            val label = row.topic
            val isNew = label != null && label.lowercase() !in known
            if (!repeated) seen[key] = line.line
            if (isNew && label != null) {
                known += label.lowercase()
                newTopics += label
            }
            if (repeated) duplicates += 1 else valid += 1
            val problem = when {
                !repeated -> null
                earlier != null -> "Repetida: igual à linha $earlier do arquivo."
                else -> "Já existe um item igual neste workspace."
            }
            val warning = if (warnings.isEmpty()) null else "${warnings.joinToString(" ")} A linha entra sem elas."
            rows += StoredRow(
                PreviewRow(
                    line.line,
                    if (repeated) RowStatus.DUPLICATE else RowStatus.VALID,
                    shown(text),
                    label,
                    isNew,
                    problem,
                    warning,
                ),
                draft,
                files,
            )
        }
        val totals = PreviewTotals(
            rows = table.rows.size,
            valid = valid,
            errors = errors,
            duplicates = duplicates,
            images = if (bundle != null) usable.size else null,
            missingImages = if (bundle != null) missingImages else null,
        )
        forget()
        val token = ids.newId()
        previews[token] = Stored(
            workspaceId,
            fileName,
            nowMs() + PREVIEW_MINUTES * MS_PER_MINUTE,
            rows,
            if (bundle != null) bytes else null,
        )
        return ImportPreview(
            token,
            fileName,
            totals,
            newTopics,
            rows.take(PREVIEW_PAGE).map { it.shown },
            rows.size > PREVIEW_PAGE,
        )
    }

    private class Judgement(val entry: String?, val problem: String?)

    /** Whether a picture named in a cell can be used: the entry of the zip, or the reason it cannot. */
    private fun judge(bundle: Bundle, name: String, judged: MutableMap<String, String?>): Judgement {
        val matches = bundle.find(name)
        if (matches.isEmpty()) return Judgement(null, "A imagem “$name” não está no .zip.")
        if (matches.size > 1) return Judgement(null, "Há mais de uma imagem chamada “$name” no .zip.")
        val entry = matches.single()
        if (entry !in judged) {
            judged[entry] = try {
                val failure = probeImage(bundle.read(entry)).failure
                when (failure) {
                    null -> null
                    ProbeFailure.UNSUPPORTED -> "“$name” não é uma imagem aceita (use PNG, JPEG, WebP ou GIF)."
                    ProbeFailure.CORRUPT -> "Não foi possível ler a imagem “$name”."
                    ProbeFailure.TOO_LARGE -> "A imagem “$name” é grande demais."
                }
            } catch (failure: ImportFailure) {
                failure.message
            }
        }
        val reason = judged[entry]
        return if (reason != null) Judgement(null, reason) else Judgement(entry, null)
    }

    private fun draftText(draft: ItemDraft) = when (draft) {
        is com.luk3rr.mind.core.contract.CardDraft -> draft.front
        is com.luk3rr.mind.core.contract.QuestionDraft -> draft.statement
    }

    private fun chosen(stored: Stored, include: List<Int>): List<StoredRow> {
        val wanted = include.toSet()
        return stored.rows.filter {
            it.draft != null &&
                (
                    it.shown.status == RowStatus.VALID ||
                        (it.shown.status == RowStatus.DUPLICATE && it.shown.line in wanted)
                    )
        }
    }

    /** Reads the pictures that the rows to be stored need from the `.zip` of a preview and stores them. */
    suspend fun prepare(
        store: WritableWorkspaceStore,
        workspaceId: Int,
        token: String,
        include: List<Int>,
    ): Result<Int> {
        val stored = lookup(workspaceId, token) ?: return expired()
        val needed = chosen(stored, include).flatMap { it.files.values.flatten() }.toSet()
        val data = stored.bundle
        if (data == null || needed.isEmpty()) return Result.Ok(0)
        val bundle = try {
            openBundle(data, formats)
        } catch (_: ImportFailure) {
            return fail(ErrorCode.IMPORT_EXPIRED, "O .zip mudou ou sumiu. Escolha o arquivo de novo.")
        }
        bundle.use {
            for (entry in needed.filter { it !in stored.refs }) {
                val result = pictures.put(store, ImagePutInput(workspaceId, it.read(entry), confirmLarge = true))
                (result as? Result.Ok)?.data?.ref?.let { ref -> stored.refs[entry] = ref }
            }
        }
        return Result.Ok(stored.refs.size)
    }

    private fun expired(): Result.Fail = fail(ErrorCode.IMPORT_EXPIRED, "A prévia expirou. Escolha o arquivo de novo.")

    /** Stores the rows that are valid, plus the duplicates the person asked for, all or none. */
    suspend fun commit(
        store: WritableWorkspaceStore,
        workspaceId: Int,
        token: String,
        include: List<Int>,
    ): Result<ImportOutcome> {
        val stored = lookup(workspaceId, token) ?: return expired()
        val rows = chosen(stored, include)
        val existingTopics = store.topicList().associate { it.name.lowercase() to it.id }
        val run = store.authoredRun("import", null)
        val now = Iso.format(nowMs())
        var created = 0
        val count = store.write {
            val runId = run ?: insertAuthoredRun("import", null, now)
            val topics = existingTopics.toMutableMap()
            for (row in rows) {
                val draft = checkNotNull(row.draft)
                val label = row.shown.topic?.let(::cleanTopic)
                val topicId = label?.let { name ->
                    topics.getOrPut(name.lowercase()) {
                        created += 1
                        insertTopic(name)
                    }
                }
                insertItem(
                    NewItem(
                        runId, if (draft is com.luk3rr.mind.core.contract.CardDraft) "card" else "question",
                        subtypeName(
                            draft,
                        ),
                        payloadOf(withPictures(draft, row, stored)).toString(), topicId, null, "", null, "",
                        "import", now,
                    ),
                )
            }
            rows.size
        }
        previews.remove(token)
        val dupRows = stored.rows.count { it.shown.status == RowStatus.DUPLICATE }
        val chosenDup = rows.count { it.shown.status == RowStatus.DUPLICATE }
        return Result.Ok(
            ImportOutcome(
                imported = count,
                skippedDuplicates = dupRows - chosenDup,
                skippedErrors = stored.rows.count { it.shown.status == RowStatus.ERROR },
                topicsCreated = created,
                images = stored.refs.size.takeIf { it > 0 },
            ),
        )
    }

    private fun subtypeName(draft: ItemDraft) = when (draft) {
        is com.luk3rr.mind.core.contract.CardDraft -> draft.subtype.name.lowercase()
        is com.luk3rr.mind.core.contract.QuestionDraft -> draft.subtype.name.lowercase()
    }

    /** The draft with the pictures stored from the zip, field by field, in the order the cells named them. */
    private fun withPictures(draft: ItemDraft, row: StoredRow, stored: Stored): ItemDraft {
        val images = LinkedHashMap<String, JsonArray>()
        for ((field, entries) in row.files) {
            val refs = entries.mapNotNull { stored.refs[it] }
            if (refs.isNotEmpty()) {
                images[field] =
                    JsonArray(refs.map { JsonObject(mapOf("hash" to JsonPrimitive(it.hash))) })
            }
        }
        return if (images.isEmpty()) draft else withImages(draft, JsonObject(images))
    }

    /** A page of the rows of a preview, optionally only the ones in one status. */
    fun rows(workspaceId: Int, token: String, status: RowStatus?, offset: Int, limit: Int): Result<RowPage> {
        val stored = lookup(workspaceId, token) ?: return expired()
        val matching = stored.rows.filter { status == null || it.shown.status == status }
        return Result.Ok(RowPage(matching.drop(offset).take(limit).map { it.shown }, matching.size))
    }

    /** Throws the preview away (the person went back or closed the dialog). */
    fun discard(workspaceId: Int, token: String) {
        if (previews[token]?.workspaceId == workspaceId) previews.remove(token)
    }

    private fun lookup(workspaceId: Int, token: String): Stored? {
        forget()
        return previews[token]?.takeIf { it.workspaceId == workspaceId }
    }

    /** Drops the previews that expired, and the oldest ones beyond the limit. */
    private fun forget() {
        val now = nowMs()
        previews.entries.removeAll { it.value.expiresAt <= now }
        while (previews.size >= MAX_PREVIEWS) previews.remove(previews.keys.first())
    }
}
