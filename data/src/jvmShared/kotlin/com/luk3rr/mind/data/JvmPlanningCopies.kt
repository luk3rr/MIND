/*
 * Filename: JvmPlanningCopies.kt
 * Created on: December 5, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.backup.ByteSink
import com.luk3rr.mind.core.planning.PlanningCopies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipOutputStream

/** Where the copies of the planning the app takes on its own stay, inside the data folder. */
internal const val PLANNING_BACKUPS = "planning-backups"

private const val DATABASE = "planning.db"

/** The backups of the planning of a data folder, over the JVM. */
internal class JvmPlanningCopies(private val dataDir: String) : PlanningCopies {
    override suspend fun write(manifestJson: String, sink: ByteSink) = withContext(Dispatchers.IO) {
        writeZip(manifestJson, SinkStream(sink))
    }

    override suspend fun keep(name: String, manifestJson: String): String = withContext(Dispatchers.IO) {
        val folder = File(dataDir, PLANNING_BACKUPS)
        createDirectories(folder.absolutePath)
        val target = File(folder, "$name.zip")
        val draft = File(folder, "$name.zip.part")
        try {
            draft.outputStream().use { writeZip(manifestJson, it) }
            renameFile(draft.absolutePath, target.absolutePath)
        } finally {
            draft.delete()
        }
        target.absolutePath
    }

    private fun writeZip(manifestJson: String, out: OutputStream) {
        val scratch = Files.createTempDirectory("mind-planning-export-").toFile()
        try {
            val snapshot = File(scratch, DATABASE)
            vacuumInto(File(dataDir, DATABASE).absolutePath, snapshot.absolutePath)
            ZipOutputStream(out).use { zip ->
                zip.putText("manifest.json", manifestJson)
                zip.putFile(DATABASE, snapshot)
            }
        } finally {
            scratch.deleteRecursively()
        }
    }
}
