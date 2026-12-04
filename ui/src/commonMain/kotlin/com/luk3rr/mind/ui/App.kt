/*
 * Filename: App.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.contract.Contract

/** Test tag of the app title, used by the composition tests. */
const val TITLE_TAG: String = "title"

/** The screens of the diagnostic app: the skeleton page and the rendering gallery. */
enum class AppTab(val label: String) {
    SKELETON("Skeleton"),
    CARDS("Cards"),
    STUDY("Estudo"),
}

/** Diagnostic app: the app name and contract version, and the gallery of reference cards. */
@Composable
fun App(initialTab: AppTab = AppTab.SKELETON, openCore: ((String) -> CoreApi)? = null, defaultDataDir: String = "") {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column {
                SecondaryTabRow(selectedTabIndex = tab.ordinal) {
                    AppTab.entries.filter { it != AppTab.STUDY || openCore != null }.forEach { entry ->
                        Tab(selected = entry == tab, onClick = { tab = entry }, text = { Text(entry.label) })
                    }
                }
                when (tab) {
                    AppTab.SKELETON -> Skeleton()
                    AppTab.CARDS -> CardGallery()
                    AppTab.STUDY -> openCore?.let { StudyTab(it, defaultDataDir) }
                }
            }
        }
    }
}

@Composable
private fun Skeleton() {
    Column(
        modifier = Modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("MIND", style = MaterialTheme.typography.headlineLarge)
        Text(Contract.describe())
    }
}
