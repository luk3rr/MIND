/*
 * Filename: CardAnswerActions.kt
 * Created on: December 27, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luk3rr.mind.core.contract.CardView
import com.luk3rr.mind.core.study.Rating
import com.luk3rr.mind.ui.controls.Button
import com.luk3rr.mind.ui.theme.RatingColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val NOTES =
    listOf(
        Triple(Rating.AGAIN, "Errei", RatingColors.again),
        Triple(Rating.HARD, "Difícil", RatingColors.hard),
        Triple(Rating.GOOD, "Bom", RatingColors.good),
        Triple(Rating.EASY, "Fácil", RatingColors.easy),
    )

/** Shows the answer and then rates it. */
@Composable
internal fun AnswerActions(
    card: CardView,
    model: StudyRunModel,
    revealed: Boolean,
    keyboardHints: Boolean,
    scope: CoroutineScope,
) {
    if (revealed) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NOTES.forEach { (rating, label, color) ->
                Button(
                    onClick = { scope.launch { model.rate(rating) } },
                    modifier = Modifier.weight(1f).testTag("rate-${rating.value}"),
                    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = RatingColors.onRating),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(withKey(label, rating.value.toString(), keyboardHints))
                        Text(interval(card, rating), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    } else {
        Button(onClick = {
            scope.launch { model.reveal() }
        }, modifier = Modifier.testTag("reveal")) { Text(withKey("Mostrar resposta", "Espaço", keyboardHints)) }
    }
}

private fun interval(card: CardView, rating: Rating): String = when (rating) {
    Rating.AGAIN -> card.previews.again
    Rating.HARD -> card.previews.hard
    Rating.GOOD -> card.previews.good
    Rating.EASY -> card.previews.easy
}
