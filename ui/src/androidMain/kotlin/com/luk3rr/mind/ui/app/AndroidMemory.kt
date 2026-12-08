/*
 * Filename: AndroidMemory.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import android.content.Context
import android.content.SharedPreferences

/** What the Android app remembers between runs, in its own preferences file, outside the data folder. */
class AndroidMemory(private val prefs: SharedPreferences) : StoredMemory() {
    constructor(context: Context) : this(context.getSharedPreferences("mind-session", Context.MODE_PRIVATE))

    override fun read(): Map<String, String> =
        prefs.all.entries.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()

    override fun write(values: Map<String, String?>) {
        val edit = prefs.edit()
        values.forEach { (key, value) -> if (value == null) edit.remove(key) else edit.putString(key, value) }
        // Android writes the file before the activity stops, so a value kept here survives closing the app.
        edit.apply()
    }
}
