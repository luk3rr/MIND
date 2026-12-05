/*
 * Filename: SampleFiles.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

private object Anchor

/**
 * Copies the frozen sample workspace to a fresh data folder, so a test may even damage it. The copy is brought to the
 * current format unless [migrated] says to keep it as it was frozen.
 */
fun copySampleDataDir(migrated: Boolean = true): File {
    val dir = Files.createTempDirectory("mind-sample-").toFile()
    dir.deleteOnExit()
    for (path in listOf("app.db", "workspaces/sample/workspace.db")) {
        val target = File(dir, path)
        target.parentFile.mkdirs()
        val source =
            checkNotNull(Anchor::class.java.getResourceAsStream("/parity/db/sample/$path")) {
                "missing sample $path"
            }
        source.use { input -> target.outputStream().use { input.copyTo(it) } }
    }
    if (migrated) migrateWorkspaces(dir)
    return dir
}

/** Copies a frozen workspace of `fixtures/parity/db/<set>` (with the folder it uses) to a fresh data folder. */
fun copyFixtureDataDir(set: String, folder: String): File {
    val dir = Files.createTempDirectory("mind-$set-").toFile()
    dir.deleteOnExit()
    // Every file the manifest lists: the two databases and, when there are any, the picture files.
    val manifest = Json.parseToJsonElement(fixtureText("db/$set/manifest.json")).jsonObject
    val listed = manifest["files"]?.jsonObject?.keys ?: emptySet()
    for (path in listed.ifEmpty { setOf("app.db", "workspaces/$folder/workspace.db") }) {
        val target = File(dir, path)
        target.parentFile.mkdirs()
        val source =
            checkNotNull(Anchor::class.java.getResourceAsStream("/parity/db/$set/$path")) { "missing $set $path" }
        source.use { input -> target.outputStream().use { input.copyTo(it) } }
    }
    migrateWorkspaces(dir)
    return dir
}

fun fixtureText(path: String): String = checkNotNull(
    Anchor::class.java.getResource("/parity/$path"),
) { "missing fixture $path" }.readText()

fun sha256(file: File): String = MessageDigest
    .getInstance(
        "SHA-256",
    ).digest(file.readBytes())
    .joinToString("") { "%02x".format(it) }
