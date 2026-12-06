/*
 * Filename: FolderExchangeTest.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data.exchange

import com.luk3rr.mind.data.scratchFolder
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val LIVE = "SELECT name FROM live_material_folder ORDER BY name"

private const val WHERE = "SELECT m.title || ' ' || coalesce(f.name, '-') FROM live_material m " +
    "LEFT JOIN live_material_folder f ON f.id = m.folder_id ORDER BY m.title"

private const val TAGS = "SELECT m.title || ' ' || t.title FROM live_material_tag t " +
    "INNER JOIN material m ON m.id = t.material_id ORDER BY m.title, lower(t.title)"

/** Folders of the materials, and the tags of them, made, moved and joined apart on several devices. */
@Suppress("TooManyFunctions") // one test per behaviour
class FolderExchangeTest {
    private val root = scratchFolder("mind-folders")
    private val base = Replica(root, "base").also {
        it.study("One")
        it.study("Two")
    }
    private val pc = Replica(root, "pc", base.database)
    private val tablet = Replica(root, "tablet", base.database)
    private val phone = Replica(root, "phone", base.database)

    @AfterTest
    fun remove() {
        root.deleteRecursively()
    }

    private fun assertSettled() {
        settle(pc, tablet, phone)
        assertEquals(pc.content(), tablet.content())
        assertEquals(pc.content(), phone.content())
        assertEquals(pc.texts(WHERE), tablet.texts(WHERE))
        assertEquals(pc.texts(WHERE), phone.texts(WHERE))
        assertEquals(pc.texts(TAGS), tablet.texts(TAGS))
        assertEquals(pc.texts(TAGS), phone.texts(TAGS))
    }

    private fun Replica.folderWith(name: String, material: String) = sql(
        "INSERT INTO material_folder (name) VALUES ('$name')",
        "UPDATE material SET folder_id = (SELECT max(id) FROM material_folder) WHERE title = '$material'",
    )

    private fun Replica.tag(material: String, title: String) = sql(
        "INSERT INTO material_tag (uid, material_id, title, created_at) VALUES ((SELECT uid FROM material " +
            "WHERE title = '$material') || ':' || lower('$title'), ${idOf("material", "title", material)}, " +
            "'$title', '2026-03-09T00:00:00.000Z') ON CONFLICT (uid) DO UPDATE SET deleted_at = NULL, " +
            "title = excluded.title",
    )

    private fun Replica.untag(material: String, title: String) = sql(
        "UPDATE material_tag SET deleted_at = '2026-03-09T00:00:00.000Z' WHERE material_id = " +
            "${idOf("material", "title", material)} AND lower(title) = lower('$title')",
    )

    @Test
    fun foldersMadeApartWithOneNameBecomeOne() {
        pc.folderWith("Site", "One")
        tablet.folderWith("site", "Two")
        phone.folderWith("SITE", "Two")
        assertSettled()
        assertEquals(1, pc.texts(LIVE).size)
        val kept = pc.texts(LIVE).single()
        assertEquals(listOf("One $kept", "Two $kept"), pc.texts(WHERE))
    }

    @Test
    fun renamingOntoTheNameOfAnotherJoinsThem() {
        pc.folderWith("Alpha", "One")
        pc.folderWith("Beta", "Two")
        settle(pc, tablet, phone)
        pc.sql("UPDATE material_folder SET name = 'Shared' WHERE name = 'Alpha'")
        tablet.sql("UPDATE material_folder SET name = 'Shared' WHERE name = 'Beta'")
        assertSettled()
        assertEquals(listOf("Shared"), pc.texts(LIVE))
        assertEquals(2, pc.texts(WHERE).count { it.endsWith("Shared") })
    }

    @Test
    fun aMaterialMovedIntoAFolderJoinedElsewhereFollowsTheJoin() {
        pc.folderWith("Alpha", "One")
        pc.folderWith("Beta", "Two")
        settle(pc, tablet, phone)
        tablet.sql("UPDATE material SET folder_id = ${idOf("material_folder", "name", "Alpha")} WHERE title = 'Two'")
        pc.sql(
            "UPDATE material SET folder_id = ${idOf("material_folder", "name", "Beta")} WHERE folder_id = " +
                idOf("material_folder", "name", "Alpha"),
            "UPDATE material_folder SET deleted_at = '2026-03-09T00:00:00.000Z', merged_into = " +
                "(SELECT uid FROM material_folder WHERE name = 'Beta') WHERE name = 'Alpha'",
        )
        assertSettled()
        assertEquals(listOf("Beta"), pc.texts(LIVE))
        assertEquals(listOf("One Beta", "Two Beta"), pc.texts(WHERE))
    }

    @Test
    fun aMaterialMovedIntoAFolderDeletedElsewhereIsInNoFolder() {
        pc.folderWith("Alpha", "One")
        settle(pc, tablet, phone)
        tablet.sql("UPDATE material SET folder_id = ${idOf("material_folder", "name", "Alpha")} WHERE title = 'Two'")
        pc.sql(
            "UPDATE material SET folder_id = NULL WHERE folder_id = ${idOf("material_folder", "name", "Alpha")}",
            "UPDATE material_folder SET deleted_at = '2026-03-09T00:00:00.000Z' WHERE name = 'Alpha'",
        )
        assertSettled()
        assertEquals(emptyList(), pc.texts(LIVE))
        assertEquals(listOf("One -", "Two -"), pc.texts(WHERE))
    }

    @Test
    fun foldersJoinedIntoEachOtherBecomeOne() {
        pc.folderWith("Alpha", "One")
        pc.folderWith("Beta", "Two")
        settle(pc, tablet, phone)
        pc.join("Alpha", "Beta")
        tablet.join("Beta", "Alpha")
        assertSettled()
        assertEquals(1, pc.texts(LIVE).size)
        assertEquals(2, pc.texts(WHERE).count { it.endsWith(pc.texts(LIVE).single()) })
    }

    @Test
    fun theSameTagOfOneMaterialIsOneRowOnEveryDevice() {
        pc.tag("One", "Exam")
        tablet.tag("One", "exam")
        assertSettled()
        assertEquals(1, pc.texts("SELECT uid FROM material_tag").size)
    }

    @Test
    fun aTagTakenAwayComesBackWhenWrittenLater() {
        pc.tag("One", "exam")
        settle(pc, tablet, phone)
        pc.untag("One", "exam")
        tablet.now += 60_000
        tablet.tag("One", "exam")
        assertSettled()
        assertEquals(listOf("One exam"), pc.texts(TAGS))
    }

    @Test
    fun aTagTakenAwayAfterwardsStaysAway() {
        pc.tag("One", "exam")
        settle(pc, tablet, phone)
        tablet.tag("One", "list")
        pc.now += 60_000
        pc.untag("One", "exam")
        assertSettled()
        assertEquals(listOf("One list"), pc.texts(TAGS))
    }

    @Test
    fun theTagsOfADeletedMaterialAreNotThere() {
        pc.tag("One", "exam")
        settle(pc, tablet, phone)
        tablet.sql("UPDATE material SET deleted_at = '2026-03-09T00:00:00.000Z' WHERE title = 'One'")
        assertSettled()
        assertEquals(emptyList(), pc.texts(TAGS))
    }

    /** What "join folders" writes. */
    private fun Replica.join(source: String, target: String) = sql(
        "UPDATE material SET folder_id = ${idOf("material_folder", "name", target)} WHERE folder_id = " +
            idOf("material_folder", "name", source),
        "UPDATE material_folder SET deleted_at = '2026-03-09T00:00:00.000Z', merged_into = " +
            "(SELECT uid FROM material_folder WHERE name = '$target') WHERE name = '$source'",
    )
}
