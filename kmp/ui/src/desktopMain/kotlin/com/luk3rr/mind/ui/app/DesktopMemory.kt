/*
 * Filename: DesktopMemory.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.app

import java.awt.Rectangle
import java.io.File
import java.util.Properties

private const val MIN_WIDTH = 600
private const val MIN_HEIGHT = 500
private const val DEFAULT_WIDTH = 1280
private const val DEFAULT_HEIGHT = 800
private const val BOUNDS = 4

/** The window as it was left: where it was while not maximized, and whether it was maximized. */
data class SavedWindow(val bounds: Rectangle?, val maximized: Boolean = false)

/**
 * Where the window opens: the saved place while it still touches a connected screen (a monitor may have been
 * unplugged), never smaller than the minimum; otherwise `null`, for the default size placed by the system.
 */
fun placeWindow(saved: Rectangle?, screens: List<Rectangle>): Rectangle? {
    if (saved == null || screens.none { it.intersects(saved) }) return null
    return Rectangle(saved.x, saved.y, maxOf(saved.width, MIN_WIDTH), maxOf(saved.height, MIN_HEIGHT))
}

/** The size of a window that has no saved place. */
fun defaultWindowSize(): Pair<Int, Int> = DEFAULT_WIDTH to DEFAULT_HEIGHT

/**
 * What the desktop app remembers between runs, in a small file of its own. With a [pinnedFolder] (the folder was given
 * to the app when it started) only what was remembered about that folder counts. A file that cannot be read or
 * written only means the app starts as it did the first time.
 */
class DesktopMemory(private val file: File, private val pinnedFolder: String? = null) : SessionMemory {
    override fun load(): LastPlace? {
        val saved = read()
        val dir = saved.getProperty("folder")
        if (dir == null || (pinnedFolder != null && dir != pinnedFolder)) return null
        val section = Section.entries.firstOrNull { it.name == saved.getProperty("section") } ?: Section.HOJE
        return LastPlace(dir, saved.getProperty("workspace")?.toIntOrNull(), section)
    }

    override fun save(place: LastPlace) = change {
        setProperty("folder", place.dataDir)
        setProperty("section", place.section.name)
        val workspace = place.workspaceId
        if (workspace == null) remove("workspace") else setProperty("workspace", workspace.toString())
    }

    // The theme is of the device, whatever the folder that is open.
    override fun theme(): ThemeChoice? = read().getProperty("theme").let { saved ->
        ThemeChoice.entries.firstOrNull { it.name == saved }
    }

    override fun saveTheme(theme: ThemeChoice) = change { setProperty("theme", theme.name) }

    override fun filter(key: String): String? = read().getProperty("filter.$key")

    override fun saveFilter(key: String, value: String?) = change {
        if (value == null) remove("filter.$key") else setProperty("filter.$key", value)
    }

    fun window(): SavedWindow {
        val saved = read()
        val numbers = saved.getProperty("window").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        val bounds = numbers.takeIf { it.size == BOUNDS }?.let { Rectangle(it[0], it[1], it[2], it[BOUNDS - 1]) }
        return SavedWindow(bounds, saved.getProperty("maximized").toBoolean())
    }

    fun saveWindow(window: SavedWindow) = change {
        window.bounds?.let { setProperty("window", "${it.x},${it.y},${it.width},${it.height}") }
        setProperty("maximized", window.maximized.toString())
    }

    private fun read(): Properties {
        val properties = Properties()
        runCatching { file.reader().use(properties::load) }
        return properties
    }

    private fun change(edit: Properties.() -> Unit) {
        val properties = read().apply(edit)
        runCatching {
            file.absoluteFile.parentFile.mkdirs()
            file.writer().use { properties.store(it, null) }
        }
    }
}
