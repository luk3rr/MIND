/*
 * Filename: StoredMemory.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

private const val FOLDER = "folder"
private const val SECTION = "section"
private const val WORKSPACE = "workspace"

/**
 * A [SessionMemory] kept as text values under keys; the platform says where they are stored. With a [pinnedFolder]
 * (the folder was given to the app when it started) only what was remembered about that folder counts. A store that
 * cannot be read or written only means the app starts as it did the first time.
 */
abstract class StoredMemory(private val pinnedFolder: String? = null) : SessionMemory {
    /** Every value kept, by key. */
    protected abstract fun read(): Map<String, String>

    /** Keeps [values] at once; a `null` value removes its key. */
    protected abstract fun write(values: Map<String, String?>)

    override fun load(): LastPlace? {
        val saved = read()
        val dir = saved[FOLDER]
        if (dir == null || (pinnedFolder != null && dir != pinnedFolder)) return null
        val section = Section.entries.firstOrNull { it.name == saved[SECTION] } ?: Section.HOJE
        return LastPlace(dir, saved[WORKSPACE]?.toIntOrNull(), section)
    }

    override fun save(place: LastPlace) = write(
        mapOf(FOLDER to place.dataDir, SECTION to place.section.name, WORKSPACE to place.workspaceId?.toString()),
    )

    // Preferences are of the device, whatever the folder that is open.
    override fun preference(key: String): String? = read()[key]

    override fun savePreference(key: String, value: String?) = write(mapOf(key to value))
}
