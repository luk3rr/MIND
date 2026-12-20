/*
 * Filename: MindApp.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.sync.ACERVO_FILES
import com.luk3rr.mind.core.sync.SyncApi
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.MindTheme
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Test tag of the title of the screen that is showing. */
const val SCREEN_TITLE_TAG: String = "screen-title"

/**
 * The app: choose the data folder, choose a workspace, then study. [nowMs] and [tzOffset] are the clock and the time
 * zone of the device.
 */
@Composable
fun MindApp(
    openCore: (String) -> CoreApi,
    defaultDataDir: String,
    nowMs: () -> Long,
    tzOffset: (Long) -> Int,
    keyboardHints: Boolean = true,
    openSync: ((String, CoreApi) -> SyncApi?)? = null,
    scanQr: (suspend () -> String?)? = null,
    pickImage: (suspend () -> ByteArray?)? = null,
    pickFile: FileChooser? = null,
    pickFiles: MultiFileChooser? = null,
    saveFile: FileSaver? = null,
    chooseFolder: FolderChooser? = null,
    pickBook: BookPicker? = null,
    saveBackup: BackupSaver? = null,
    chooseBackup: BackupChooser? = null,
    readerWindow: ReaderWindowHost? = null,
    updates: UpdateNotices? = null,
    memory: SessionMemory? = null,
    quickSwitch: QuickSwitch? = null,
    brand: AppBrand = AppBrand(),
    /** Where a desktop window sends the Esc nothing else used, to step back like the back button of Android. */
    backKey: BackKey? = null,
    /** Where a desktop window sends the keys of the open PDFs (Ctrl+Tab, Ctrl+W). */
    pdfKeys: PdfKeys? = null,
    /** The MCP server of the desktop app; `null` where the app has none. */
    mcp: com.luk3rr.mind.core.mcp.McpControl? = null,
) {
    val model = remember { AppModel(openCore, defaultDataDir, openSync, memory) }
    LaunchedEffect(model) { model.resume() }
    LaunchedEffect(model) {
        snapshotFlow { model.pdfsToRemember() }.filterNotNull().collect(model::rememberPdfs)
    }
    // A screen that goes away closes its port and leaves the network, or the next one cannot listen where it did.
    DisposableEffect(model) { onDispose { model.close() } }
    val appearance = remember { Appearance(memory) }
    // Choosing a tab may change the workspace, so it runs above the screens.
    val rootScope = rememberCoroutineScope()
    if (pdfKeys != null) AttachPdfKeys(pdfKeys, model, rootScope)
    // The core exists once a folder is open; the stage is what tells that it changed.
    val notices = updateModel(model.core.takeIf { model.stage != Stage.Folder }, updates)
    // The tools of the MCP server act on the core of the folder that is open, and stop when none is.
    if (mcp != null) {
        val openCore = model.core.takeIf { model.stage != Stage.Folder }
        LaunchedEffect(mcp, model) { mcp.changes.collect { model.dataChangedOutside() } }
        DisposableEffect(mcp, openCore) {
            mcp.attach(openCore)
            onDispose { mcp.attach(null) }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalUpdates provides notices,
        LocalMcp provides mcp,
        LocalImagePicker provides pickImage,
        LocalFileChooser provides pickFile,
        LocalMultiFileChooser provides pickFiles,
        LocalFileSaver provides saveFile,
        LocalFolderChooser provides chooseFolder,
        LocalBookPicker provides pickBook,
        LocalBackupSaver provides saveBackup,
        LocalBackupChooser provides chooseBackup,
        LocalReaderWindows provides readerWindow,
        LocalQuickSwitch provides quickSwitch,
        LocalAppearance provides appearance,
        LocalBrand provides brand,
        LocalBackKey provides backKey,
        LocalPdfActions provides remember(model, rootScope) { PdfActions(model, rootScope) },
    ) {
        val dark = appearance.dark()
        SystemBarsLook(dark)
        ImmersiveScreen(model.pdfs.view.focus)
        // A book that was asked for goes on arriving only while the tablet is awake.
        val arriving = model.sync?.api?.files?.collectAsState()
        KeepScreenOn(arriving?.value?.current?.group == ACERVO_FILES)
        MindTheme(dark, appearance.textSize.scale) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                // The app is drawn behind the bars of the system (Android 15 and later); its content stays clear of
                // them, of the camera cutout and of the keyboard.
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Stages(model, tzOffset, keyboardHints, nowMs, scanQr)
                }
                BookWindows(model.acervo, keyboardHints)
            }
        }
    }
}

/** Makes the keys of the window act on the open PDFs while the app is on screen. */
@Composable
private fun AttachPdfKeys(keys: PdfKeys, model: AppModel, scope: CoroutineScope) {
    DisposableEffect(keys, model, scope) {
        keys.step = { by ->
            val any = model.pdfs.tabs.isNotEmpty()
            if (any) scope.launch { model.stepPdf(by) }
            any
        }
        keys.close = {
            val shown = model.pdfs.visible
            if (shown != null) scope.launch { model.closePdf(shown) }
            shown != null
        }
        keys.another = {
            val any = model.pdfs.tabs.isNotEmpty()
            if (any) model.pdfs.picking = true
            any
        }
        onDispose {
            keys.step = null
            keys.another = null
            keys.close = null
        }
    }
}

/** The screen of the stage the app is in: the data folder, the list of workspaces or a workspace. */
@Composable
private fun Stages(
    model: AppModel,
    tzOffset: (Long) -> Int,
    keyboardHints: Boolean,
    nowMs: () -> Long,
    scanQr: (suspend () -> String?)?,
) {
    val scope = rememberCoroutineScope()
    if (model.stage is Stage.Workspaces) WorkspacesBack(model)
    when (val stage = model.stage) {
        Stage.Folder -> FolderScreen(model) { scope.launch { model.openFolder() } }

        is Stage.Workspaces -> {
            PdfPickerHost(model, null, keyboardHints)
            WorkspacesStage(model, stage, tzOffset, keyboardHints, scanQr)
        }

        is Stage.Inside -> MindShell(model, stage.workspace, nowMs, tzOffset, keyboardHints, scanQr)
    }
}

/** What is on the screen while no workspace is open: the reader, or the list and what covers it. */
@Composable
private fun WorkspacesStage(
    model: AppModel,
    stage: Stage.Workspaces,
    tzOffset: (Long) -> Int,
    keyboardHints: Boolean,
    scanQr: (suspend () -> String?)?,
) {
    val scope = rememberCoroutineScope()
    model.pdfs.visible?.let {
        PdfScreen(model, it, keyboardHints, Modifier.padding(if (model.readsBare) 0.dp else Space.l))
    } ?: Column {
        SectionRow {}
        if (model.syncOpen && model.sync != null) {
            SyncStandalone(model, tzOffset, scanQr) { scope.launch { model.backToWorkspaces() } }
        } else if (model.acervoOpen) {
            AcervoScreen(
                model.acervo,
                model::closeAcervo,
                model::openDevices.takeIf { model.sync != null },
            )
        } else {
            WorkspacesScreen(model, stage) { workspace -> scope.launch { model.open(workspace) } }
            if (model.askingToClaim) {
                ClaimDialog(true, { scope.launch { model.claim() } }, model::cancelClaim)
            }
        }
    }
}

/**
 * Back over the list of workspaces closes the screen open over it (a sub-screen of the devices, the devices, the
 * catalog of books); on the list itself the system keeps the button and the app closes.
 */
@Composable
private fun WorkspacesBack(model: AppModel) {
    val scope = rememberCoroutineScope()
    val sync = model.sync
    val devices = model.syncOpen && sync != null
    val reading = model.pdfs.visible != null
    BackStep(enabled = reading || devices || model.acervoOpen) {
        when {
            reading -> model.hidePdf()

            devices && sync.view != SyncView.Devices -> sync.back()

            devices -> {
                model.closeDevices()
                scope.launch { model.backToWorkspaces() }
            }

            else -> model.closeAcervo()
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
            "A pasta onde o MIND guarda os seus dados. Ele só grava depois que você liberar a pasta.",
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
