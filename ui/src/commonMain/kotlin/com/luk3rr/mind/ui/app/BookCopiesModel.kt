/*
 * Filename: BookCopiesModel.kt
 * Created on: December 10, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.luk3rr.mind.core.AcervoApi
import com.luk3rr.mind.core.acervo.BookView
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.sync.ByteSink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val UNAVAILABLE = "O acervo não está disponível."

/** A PDF the person chose on this device: its name and a way to stream its bytes. */
class PickedBook(val name: String, val write: suspend (ByteSink) -> Unit)

/** Opens the file chooser of the device for a PDF; `null` when the person gives up. */
typealias BookPicker = suspend () -> PickedBook?

/** The chooser of PDFs, on the devices where books are added through the app. */
val LocalBookPicker = staticCompositionLocalOf<BookPicker?> { null }

/** Adding PDFs, asking for the books of other devices and removing the copies of this one. */
class BookCopiesModel(
    private val api: () -> AcervoApi?,
    private val reload: suspend () -> Unit,
    private val scope: CoroutineScope,
) {
    /** The name of the file being copied into the catalog now. */
    var adding: String? by mutableStateOf(null)
        private set

    /** What the last addition or request did, to tell the person. */
    var notice: String? by mutableStateOf(null)
        private set

    fun dismissNotice() {
        notice = null
    }

    /** Asks for a PDF and makes it a book of the catalog; the copy goes on when the screen is left. */
    fun add(pick: BookPicker) {
        if (adding != null) return
        scope.launch {
            val picked = pick() ?: return@launch
            adding = picked.name
            notice = null
            try {
                notice = added(picked)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
                notice = "Não foi possível copiar “${picked.name}”."
            } finally {
                adding = null
                reload()
            }
        }
    }

    private suspend fun added(picked: PickedBook): String {
        val acervo = api() ?: return UNAVAILABLE
        return when (val result = acervo.add(picked.name, picked.write)) {
            is Result.Fail -> result.error.message

            is Result.Ok ->
                if (result.data.known) {
                    "“${picked.name}” já estava no catálogo: agora também está neste aparelho."
                } else {
                    "“${picked.name}” entrou no Acervo."
                }
        }
    }

    /** Asks for the file of a book, or tries again; `null` when it worked, else what to tell the person. */
    suspend fun ask(book: BookView, format: String? = null): String? = change { it.ask(book.uid, format) }

    suspend fun cancel(book: BookView): String? = change { it.cancel(book.uid) }

    /** Deletes the copy of this device; the book stays in the catalog. `null` when it worked. */
    suspend fun remove(book: BookView, format: String? = null): String? = change { it.removeCopy(book.uid, format) }

    private suspend fun change(action: suspend (AcervoApi) -> Result<*>): String? {
        val acervo = api() ?: return UNAVAILABLE
        val result = action(acervo)
        reload()
        return (result as? Result.Fail)?.error?.message?.also { notice = it }
    }
}
