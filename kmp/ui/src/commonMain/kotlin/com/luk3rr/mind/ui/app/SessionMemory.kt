/*
 * Filename: SessionMemory.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

/** Where the person was: the data folder, and the workspace and section that were open, if one was. */
data class LastPlace(val dataDir: String, val workspaceId: Int? = null, val section: Section = Section.HOJE)

/** What this device remembers between runs of the app; the platform keeps it outside the data folder. */
interface SessionMemory {
    fun load(): LastPlace?

    fun save(place: LastPlace)

    /** The theme chosen on this device, `null` before one is. */
    fun theme(): ThemeChoice? = null

    fun saveTheme(theme: ThemeChoice) = Unit

    /** The filter of a study queue as it was last left; [key] names the folder, the workspace and the screen. */
    fun filter(key: String): String? = null

    fun saveFilter(key: String, value: String?) = Unit
}
