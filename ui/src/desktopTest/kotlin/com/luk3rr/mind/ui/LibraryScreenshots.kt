/*
 * Filename: LibraryScreenshots.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.AnalysisState
import com.luk3rr.mind.core.contract.FolderChoice
import com.luk3rr.mind.core.contract.FolderView
import com.luk3rr.mind.ui.app.BibliotecaModel
import com.luk3rr.mind.ui.app.BibliotecaScreen
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

private const val NARROW = 600

/** Pictures of the library screens; written only when `MIND_SCREENSHOTS` names a folder. */
@OptIn(ExperimentalTestApi::class)
class LibraryScreenshots {
    private val folder: File? = System.getenv("MIND_SCREENSHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun shoot(
        name: String,
        dark: Boolean,
        width: Int,
        shown: ScriptedLibrary? = null,
        prepare: suspend (BibliotecaModel) -> Unit,
    ) {
        val target = folder ?: return
        runComposeUiTest {
            val library = shown ?: library()
            val model = BibliotecaModel(ScriptedCore(ScriptedStudy(cards(1)), library = library), 1)
            runBlocking {
                model.load()
                prepare(model)
            }
            setContent {
                MindTheme(darkTheme = dark) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.luk3rr.mind.ui.app.LocalMultiFileChooser provides { emptyList() },
                    ) {
                        Surface(
                            Modifier.width(width.dp).height(900.dp),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            Box(Modifier.fillMaxSize().padding(24.dp)) { BibliotecaScreen(model, canWrite = true) }
                        }
                    }
                }
            }
            waitForIdle()
            target.mkdirs()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(target, "$name.png"))
        }
    }

    /** Two folders, with tags on the materials of the first. */
    private fun folderLibrary() = ScriptedLibrary(
        mutableListOf(
            material(
                1,
                "Limites e continuidade",
                AnalysisState.DONE,
            ).copy(folderId = 10, tags = listOf("lista", "prova")),
            material(2, "Derivadas, resumo").copy(folderId = 10, tags = listOf("prova")),
            material(3, "Anotações soltas"),
        ),
    ).also { it.folders += listOf(FolderView(10, "Cálculo I", 0), FolderView(11, "Site da disciplina", 0)) }

    @Test
    fun screens() {
        for ((suffix, dark, width) in listOf(
            Triple("desktop-escuro", true, 1000),
            Triple("tablet-claro", false, 800),
        )) {
            shoot("biblioteca-1-materiais-$suffix", dark, width) {}
            shoot("biblioteca-2-trechos-$suffix", dark, width) { it.openChunks(it.materials.first()) }
            shoot("biblioteca-4-adicionar-$suffix", dark, width) {
                it.addFile(com.luk3rr.mind.ui.app.PickedFile("Aula 1.md", "# Aula\ntexto".encodeToByteArray()))
            }
            val states = ScriptedLibrary(
                mutableListOf(
                    material(1, "Biologia celular", AnalysisState.DONE),
                    material(2, "Notas de geologia"),
                    material(3, "Direito administrativo", AnalysisState.FAILED),
                    material(4, "Língua portuguesa", AnalysisState.PAUSED),
                ),
            )
            shoot("biblioteca-5-analise-$suffix", dark, width, states) {}
            shoot("biblioteca-3-busca-$suffix", dark, width) {
                it.query = "célula"
                it.search()
            }
            shoot("biblioteca-6-pastas-$suffix", dark, width, folderLibrary()) { it.chooseFolder(FolderChoice(10)) }
            shoot("biblioteca-7-pastas-tags-$suffix", dark, width, folderLibrary()) {
                it.toggleTag("prova")
                it.toggleSelected(1)
            }
        }
        for (dark in listOf(true, false)) {
            val suffix = if (dark) "escuro" else "claro"
            shoot("biblioteca-8-pastas-estreita-$suffix", dark, NARROW, folderLibrary()) {
                it.chooseFolder(FolderChoice(10))
            }
        }
    }
}
