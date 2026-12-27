/*
 * Filename: KeyHint.kt
 * Created on: December 26, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

/** A label with the key that does the same, on a device with a keyboard: "Desfazer (Ctrl+Z)". */
internal fun withKey(label: String, key: String, keyboardHints: Boolean) = if (keyboardHints) "$label ($key)" else label
