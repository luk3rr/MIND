/*
 * Filename: LibraryExtras.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.MaterialView
import com.luk3rr.mind.core.listing.sortedByName
import com.luk3rr.mind.ui.controls.OutlinedButton
import com.luk3rr.mind.ui.controls.TOUCH_TARGET

/** The order of the list of materials; [RECENT] is the one the core answers with. */
enum class MaterialOrder(val label: String) {
    RECENT("Mais recentes"),
    NAME("Nome (A a Z)"),
    NAME_REVERSED("Nome (Z a A)"),
    ;

    fun sort(materials: List<MaterialView>): List<MaterialView> = when (this) {
        RECENT -> materials
        NAME -> materials.sortedByName { it.title }
        NAME_REVERSED -> materials.sortedByName { it.title }.asReversed()
    }
}

private const val MATERIAL_ORDER_KEY = "materials.order"

/** The order of the materials, one for every workspace; this device keeps it. */
class MaterialSorting(private val memory: SessionMemory? = null) {
    var order by mutableStateOf(memory.chosen(MATERIAL_ORDER_KEY, MaterialOrder.RECENT))
        private set

    fun orderBy(next: MaterialOrder) {
        order = next
        memory?.savePreference(MATERIAL_ORDER_KEY, next.name)
    }
}

/** The pre-test as the library offers it: whether a round was left in the middle, and how to open it. */
class LibraryPretests(val unfinished: (Int) -> Boolean = { false }, val open: ((Int, String) -> Unit)? = null)

@Composable
internal fun SortChooser(model: BibliotecaModel) {
    Chooser(
        "materials-sort",
        "Ordem",
        model.order.label,
        MaterialOrder.entries.map { order -> Choice(order.label) { model.orderBy(order) } },
    )
}

/** How many questions of the material were never seen, and the way into its pre-test. */
@Composable
internal fun PretestOffer(material: MaterialView, canWrite: Boolean, pretests: LibraryPretests) {
    val eligible = material.pretestEligible ?: 0
    val unfinished = pretests.unfinished(material.id)
    if (eligible <= 0 && !unfinished) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text("$eligible questões novas para o pré-teste", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val open = pretests.open
        if (open != null && canWrite) {
            OutlinedButton(
                { open(material.id, material.title) },
                Modifier.heightIn(min = TOUCH_TARGET).testTag("pretest-material-${material.id}"),
            ) { Text(if (unfinished) "Continuar pré-teste" else "Pré-teste") }
        }
    }
}
