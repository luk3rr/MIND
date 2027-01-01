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

    /**
     * A choice kept on this device, such as the theme or the filter of a study queue; `null` before one is made. A
     * [key] about a folder names the folder in it.
     */
    fun preference(key: String): String? = null

    fun savePreference(key: String, value: String?) = Unit
}

/**
 * The [T] kept by name under [key]; [default] where none was kept or the one kept is no longer offered.
 */
internal inline fun <reified T : Enum<T>> SessionMemory?.chosen(key: String, default: T): T {
    val kept = this?.preference(key)
    return enumValues<T>().firstOrNull { it.name == kept } ?: default
}
