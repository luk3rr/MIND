/*
 * Filename: ShellContent.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

@file:Suppress("MatchingDeclarationName") // the file is about the composable, not what it is given

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.WorkspaceInfo
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TextButton
import com.luk3rr.mind.ui.theme.Space
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What is on the screen of an open workspace. */
internal class ShellScreen(
    val model: AppModel,
    val workspace: WorkspaceInfo,
    val models: ShellModels,
    val sections: List<Section>,
    val section: Section,
    val choose: (Section) -> Unit,
    val keyboardHints: Boolean,
    val tzOffset: (Long) -> Int,
)

/**
 * Beside the menu: the tabs of the entry, flush with the top, and under them the notices and the screen, or what covers
 * it (the reader, the first setup). [wide] says whether the frame already shows the workspace and the stopwatch.
 */
@Composable
internal fun ShellContent(
    screen: ShellScreen,
    pictures: PictureLoader,
    modifier: Modifier,
    wide: Boolean,
    section: @Composable () -> Unit,
) {
    val model = screen.model
    val models = screen.models
    val pdf = model.pdfs.visible
    val setup = models.setup.step != null
    ReaderEntries(pictures, models, screen.section, model::goTo) {
        PdfPickerHost(model, screen.workspace, screen.keyboardHints)
        val bare = model.readsBare
        Column(modifier) {
            if (pdf == null && !setup) {
                if (MenuEntry.of(screen.section) == MenuEntry.PLANO) PlanHeader(screen)
                SectionRow { SectionTabs(screen.sections, screen.section, screen.choose) }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .padding(horizontal = if (bare) 0.dp else Space.l, vertical = if (bare) 0.dp else Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                if (!bare) Banners(model)
                if (pdf != null) {
                    PdfScreen(model, pdf, screen.keyboardHints)
                } else if (setup) {
                    SetupScreen(models.configuracoes, models.setup) {
                        models.setup.close()
                        model.goTo(Section.HOJE)
                    }
                } else {
                    if (!model.aiNoticeHidden) {
                        SetupBanner(models.configuracoes, !model.readOnly, models.setup::open) {
                            model.aiNoticeHidden = true
                        }
                    }
                    if (!wide) NarrowExtras(screen)
                    ShellTimeOffer(screen)
                    val showNotice = { model.aiNoticeHidden = false }.takeIf { model.aiNoticeHidden }
                    CompositionLocalProvider(
                        LocalOpenSetup provides models.setup::open,
                        LocalShowSetupNotice provides showNotice,
                        content = section,
                    )
                }
            }
        }
    }
}

/** The offer of uncounted time, over the screens of the workspace; the reader shows its own. */
@Composable
private fun ShellTimeOffer(screen: ShellScreen) {
    val model = screen.model
    val core = model.core
    if (core == null || model.readOnly) return
    val workspace = WorkspaceOnlyInput(screen.workspace.id)
    val timer = watchTimer(screen.workspace.id) { (core.time.state(workspace) as? Result.Ok)?.data }
    MissedTimeOffer(timer) { count ->
        if (count) core.time.acceptMissed(workspace) else core.time.dismissMissed(workspace)
    }
}

/** What the screens of the planning have over them: the queue, read again when what the app may do changes. */
@Composable
private fun PlanHeader(screen: ShellScreen) {
    val planning = screen.models.planning
    LaunchedEffect(planning, screen.model.readOnly, LocalDataRevision.current) { planning.load() }
    PlanBand(planning) { subject ->
        // Choosing the section closes what was open over it, so the board is opened after.
        screen.choose(Section.PLANO)
        planning.openBoard(subject)
    }
    val opener = rememberMentionOpener(screen)
    CompositionLocalProvider(LocalMentionOpener provides opener) { PlanDialogs(planning, screen.tzOffset) }
}

/** A narrow window has neither the side menu nor the status bar: the way back and the stopwatch go over the screen. */
@Composable
private fun NarrowExtras(screen: ShellScreen) {
    val model = screen.model
    // In one line while there is room, so that the screen keeps its height.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        BackToWorkspaces(model, rememberCoroutineScope())
        if (screen.section != Section.HOJE && screen.section != Section.TEMPO) {
            TimerStrip(checkNotNull(model.core), screen.workspace.id, enabled = !model.readOnly, compact = true)
        }
    }
}

/** A way back to the list of workspaces, to open another one or to make, rename and delete workspaces. */
@Composable
private fun BackToWorkspaces(model: AppModel, scope: CoroutineScope) {
    TextButton({ scope.launch { model.backToWorkspaces() } }, Modifier.testTag("back-to-workspaces")) {
        Text("‹ Workspaces")
    }
}

/** The notices that explain why the app cannot write, and how to fix it when the person can. */
@Composable
private fun Banners(model: AppModel) {
    UpdateBanner()
    model.error?.let { Notice(it, MaterialTheme.colorScheme.error) }
    if (model.writerActive) {
        Notice(
            "Outro app parece estar usando esta pasta. O MIND novo só lê para não estragar os dados.",
            MaterialTheme.colorScheme.error,
        )
    } else if (model.readOnly) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(model.readOnlyHint, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = model::askToClaim, modifier = Modifier.testTag("claim-open")) {
                Text("Liberar a gravação")
            }
        }
    }
}
