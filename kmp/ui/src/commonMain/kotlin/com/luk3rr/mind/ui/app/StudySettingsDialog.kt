/*
 * Filename: StudySettingsDialog.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.StudySaveSettingsInput
import com.luk3rr.mind.core.contract.StudySettingsInfo
import com.luk3rr.mind.core.contract.TodayStudy
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.controls.OutlinedTextField
import com.luk3rr.mind.ui.controls.TOUCH_TARGET
import com.luk3rr.mind.ui.controls.TextButton
import kotlinx.coroutines.launch

/** What is not a number is sent as one out of every range, so the core says what the field accepts. */
private const val NOT_A_NUMBER = -1

/** The settings of the study as they are typed. */
data class StudyForm(
    val newPerDay: String,
    val dailyGoal: String,
    val retention: String,
    val maximumInterval: String,
    val learningSteps: String,
    val relearningSteps: String,
    val fuzz: Boolean,
) {
    /** The form with the repetition algorithm back to its defaults; the daily routine stays as typed. */
    fun withAlgorithmOf(defaults: StudySettingsInfo): StudyForm = of(defaults).copy(
        newPerDay = newPerDay,
        dailyGoal = dailyGoal,
    )

    fun toInput(workspaceId: Int) = StudySaveSettingsInput(
        workspaceId,
        newPerDay = newPerDay.trim().toIntOrNull() ?: NOT_A_NUMBER,
        dailyGoal = dailyGoal.trim().toIntOrNull() ?: NOT_A_NUMBER,
        desiredRetention = retention.trim().replace(',', '.').toDoubleOrNull() ?: NOT_A_NUMBER.toDouble(),
        maximumInterval = maximumInterval.trim().toIntOrNull() ?: NOT_A_NUMBER,
        learningSteps = learningSteps.trim(),
        relearningSteps = relearningSteps.trim(),
        enableFuzz = fuzz,
    )

    companion object {
        fun of(settings: StudySettingsInfo) = StudyForm(
            settings.newPerDay.toString(),
            settings.dailyGoal.toString(),
            settings.desiredRetention.toString().replace('.', ','),
            settings.maximumInterval.toString(),
            settings.learningSteps,
            settings.relearningSteps,
            settings.enableFuzz,
        )
    }
}

/** The settings of the study; the dialog stays open, with the reason, until what was typed is accepted. */
@Composable
internal fun StudySettingsDialog(
    today: TodayStudy,
    onClose: () -> Unit,
    onSave: suspend (StudyForm) -> String?,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var form by remember { mutableStateOf(StudyForm.of(today.settings)) }
    var problem: String? by remember { mutableStateOf(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ajustes de estudo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DailyFields(form) { form = it }
                    AlgorithmFields(form) { form = it }
                    TextButton(
                        { form = form.withAlgorithmOf(today.defaults) },
                        Modifier.heightIn(min = TOUCH_TARGET).testTag("settings-restore"),
                    ) { Text("Restaurar padrões do algoritmo") }
                }
                // Outside the scroll, so the reason of a refusal is always in sight.
                problem?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("settings-error"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        problem = onSave(form)
                        if (problem == null) {
                            onSaved()
                            onClose()
                        }
                    }
                },
                modifier = Modifier.testTag("settings-save"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } },
    )
}

@Composable
private fun DailyFields(form: StudyForm, change: (StudyForm) -> Unit) {
    Setting("Cards novos por dia", form.newPerDay, "settings-new", "De 0 a 500. Revisões não contam.") {
        change(form.copy(newPerDay = it))
    }
    Setting("Meta diária de cards", form.dailyGoal, "settings-goal", "De 1 a 2000; aparece em Hoje.") {
        change(form.copy(dailyGoal = it))
    }
}

@Composable
private fun AlgorithmFields(form: StudyForm, change: (StudyForm) -> Unit) {
    Text("Algoritmo de repetição (FSRS)", style = MaterialTheme.typography.titleMedium)
    Text("Vale apenas para as próximas revisões.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Setting(
        "Retenção desejada",
        form.retention,
        "settings-retention",
        "De 0,70 a 0,99. Maior: mais revisões e intervalos mais curtos.",
    ) { change(form.copy(retention = it)) }
    Setting("Intervalo máximo (dias)", form.maximumInterval, "settings-max", "De 1 a 36500.") {
        change(form.copy(maximumInterval = it))
    }
    Setting("Passos de aprendizado", form.learningSteps, "settings-learning", "De um card novo, como 1m 10m.") {
        change(form.copy(learningSteps = it))
    }
    Setting("Passos de reaprendizado", form.relearningSteps, "settings-relearning", "Depois de um erro, como 10m.") {
        change(form.copy(relearningSteps = it))
    }
    Row(
        Modifier.heightIn(min = TOUCH_TARGET),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Switch(form.fuzz, { change(form.copy(fuzz = it)) }, Modifier.testTag("settings-fuzz"))
        Text("Variação aleatória nos intervalos")
    }
}

@Composable
private fun Setting(label: String, value: String, tag: String, hint: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        onChange,
        Modifier.fillMaxWidth().testTag(tag),
        label = { Text(label) },
        supportingText = { Text(hint) },
        singleLine = true,
    )
}
