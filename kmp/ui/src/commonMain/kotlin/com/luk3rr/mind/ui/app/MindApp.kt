/*
 * Filename: MindApp.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.ui.theme.MindTheme
import kotlinx.coroutines.launch

/** Test tag of the title of the screen that is showing. */
const val SCREEN_TITLE_TAG: String = "screen-title"

/**
 * The app: choose the data folder, choose a workspace, then study. [protectedFolders] are folders the app must
 * never write to (the data of the Electron app); [nowMs] and [tzOffset] are the clock and the time zone of the device.
 */
@Composable
fun MindApp(
    openCore: (String) -> CoreApi,
    defaultDataDir: String,
    nowMs: () -> Long,
    tzOffset: (Long) -> Int,
    protectedFolders: Set<String> = emptySet(),
    keyboardHints: Boolean = true,
    openSync: ((String, CoreApi) -> SyncApi?)? = null,
    scanQr: (suspend () -> String?)? = null,
    pickImage: (suspend () -> ByteArray?)? = null,
    pickFile: FileChooser? = null,
    saveFile: FileSaver? = null,
    saveBackup: BackupSaver? = null,
    chooseBackup: BackupChooser? = null,
    readerWindow: ReaderWindowHost? = null,
    updates: UpdateNotices? = null,
    memory: SessionMemory? = null,
    quickSwitch: QuickSwitch? = null,
) {
    val model = remember { AppModel(openCore, defaultDataDir, protectedFolders, openSync, memory) }
    LaunchedEffect(model) { model.resume() }
    val scope = rememberCoroutineScope()
    val appearance = remember { Appearance(memory) }
    // The core exists once a folder is open; the stage is what tells that it changed.
    val notices = updateModel(model.core.takeIf { model.stage != Stage.Folder }, updates)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalUpdates provides notices,
        LocalImagePicker provides pickImage,
        LocalFileChooser provides pickFile,
        LocalFileSaver provides saveFile,
        LocalBackupSaver provides saveBackup,
        LocalBackupChooser provides chooseBackup,
        LocalReaderWindows provides readerWindow,
        LocalQuickSwitch provides quickSwitch,
        LocalAppearance provides appearance,
    ) {
        MindTheme(appearance.dark()) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when (val stage = model.stage) {
                    Stage.Folder -> FolderScreen(model) { scope.launch { model.openFolder() } }

                    is Stage.Workspaces ->
                        if (model.syncOpen && model.sync != null) {
                            SyncStandalone(model, tzOffset, scanQr) { scope.launch { model.backToWorkspaces() } }
                        } else {
                            WorkspacesScreen(model, stage) { workspace -> scope.launch { model.open(workspace) } }
                        }

                    is Stage.Inside -> MindShell(model, stage.workspace, nowMs, tzOffset, keyboardHints, scanQr)
                }
            }
        }
    }
}

/** The notices of new versions of the open folder, kept up to date while the app runs. */
@Composable
private fun updateModel(core: CoreApi?, updates: UpdateNotices?): UpdateModel? {
    if (core == null || updates == null) return null
    val model = remember(core) { UpdateModel(core) }
    LaunchedEffect(model) { model.run(updates) }
    return model
}

@Composable
private fun FolderScreen(model: AppModel, onOpen: () -> Unit) {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("MIND", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag(SCREEN_TITLE_TAG))
        Text("Pasta de dados", style = MaterialTheme.typography.titleMedium)
        Text(
            "Use uma cópia da pasta de dados do MIND. O app novo só grava numa pasta que você marcar como cópia.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = model.dataDir,
            onValueChange = { model.dataDir = it },
            label = { Text("Pasta") },
            modifier = Modifier.fillMaxWidth(),
        )
        model.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = onOpen) { Text("Abrir") }
        if (model.emptyFolder) {
            val scope = rememberCoroutineScope()
            Text(
                "Esta pasta está vazia ou não existe. Você pode começar do zero nela.",
                Modifier.testTag("folder-empty"),
            )
            Button({ scope.launch { model.startFolder() } }, Modifier.testTag("folder-start")) {
                Text("Começar do zero nesta pasta")
            }
        }
    }
}

/** The screens of synchronization over the list of workspaces: a device without workspaces can pair too. */
@Composable
private fun SyncStandalone(
    model: AppModel,
    tzOffset: (Long) -> Int,
    scanQr: (suspend () -> String?)?,
    onBack: () -> Unit,
) {
    val sync = checkNotNull(model.sync)
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(
            {
                model.closeDevices()
                onBack()
            },
            Modifier.testTag("back-from-devices"),
        ) { Text("‹ Workspaces") }
        SyncContent(sync, tzOffset, scanQr)
    }
}
