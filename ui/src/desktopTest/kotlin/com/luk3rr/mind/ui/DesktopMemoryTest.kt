/*
 * Filename: DesktopMemoryTest.kt
 * Created on: December 3, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui

import com.luk3rr.mind.ui.app.DesktopMemory
import com.luk3rr.mind.ui.app.LastPlace
import com.luk3rr.mind.ui.app.SavedWindow
import com.luk3rr.mind.ui.app.Section
import com.luk3rr.mind.ui.app.placeWindow
import java.awt.Rectangle
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val screen = Rectangle(0, 0, 1920, 1080)

class DesktopMemoryTest {
    private val folder = Files.createTempDirectory("mind-memory").toFile()
    private val file = File(folder, "new/session.properties")

    @AfterTest
    fun remove() {
        folder.deleteRecursively()
    }

    @Test
    fun whatWasSavedComesBackInTheNextRun() {
        assertNull(DesktopMemory(file).load())
        DesktopMemory(file).save(LastPlace("/home/a b/dados", 3, Section.REVISAO))
        DesktopMemory(file).saveWindow(SavedWindow(Rectangle(10, 20, 900, 700), maximized = true))

        assertEquals(LastPlace("/home/a b/dados", 3, Section.REVISAO), DesktopMemory(file).load())
        assertEquals(SavedWindow(Rectangle(10, 20, 900, 700), true), DesktopMemory(file).window())

        DesktopMemory(file).save(LastPlace("/home/a b/dados"))
        assertEquals(LastPlace("/home/a b/dados"), DesktopMemory(file).load())
    }

    @Test
    fun theThemeIsRememberedForEveryFolder() {
        assertNull(DesktopMemory(file).preference("theme"))
        DesktopMemory(file).savePreference("theme", "LIGHT")
        assertEquals("LIGHT", DesktopMemory(file, pinnedFolder = "/any").preference("theme"))

        DesktopMemory(file).savePreference("theme", null)
        assertNull(DesktopMemory(file).preference("theme"))
    }

    @Test
    fun aFolderGivenAtStartOnlyTakesWhatWasRememberedAboutIt() {
        DesktopMemory(file).save(LastPlace("/one", 3, Section.CHAT))

        assertNull(DesktopMemory(file, pinnedFolder = "/other").load())
        assertEquals(LastPlace("/one", 3, Section.CHAT), DesktopMemory(file, pinnedFolder = "/one").load())
    }

    @Test
    fun aDamagedFileAndOneThatCannotBeWrittenAreLikeTheFirstRun() {
        file.parentFile.mkdirs()
        file.writeText("folder=/one\nworkspace=x\nsection=GONE\nwindow=1,2,3\n")
        assertEquals(LastPlace("/one"), DesktopMemory(file).load())
        assertEquals(SavedWindow(null), DesktopMemory(file).window())

        val impossible = DesktopMemory(File(file, "below-a-file"))
        impossible.save(LastPlace("/two"))
        assertNull(impossible.load())
    }

    @Test
    fun aSavedPlaceIsUsedOnlyWhileAScreenShowsItAndNeverTooSmall() {
        assertEquals(Rectangle(10, 20, 900, 700), placeWindow(Rectangle(10, 20, 900, 700), listOf(screen)))
        assertEquals(Rectangle(10, 20, 600, 500), placeWindow(Rectangle(10, 20, 100, 100), listOf(screen)))
        assertNull(placeWindow(Rectangle(4000, 20, 900, 700), listOf(screen)))
        assertNull(placeWindow(null, listOf(screen)))
    }
}
