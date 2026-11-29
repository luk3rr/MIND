/*
 * Filename: AndroidManifestTest.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Android app declares the network permission and nothing else: it opens a port only while sync is on. */
class AndroidManifestTest {
    @Test
    fun theAppAsksForTheNetworkAndNothingElse() {
        val manifest = File("../androidApp/src/main/AndroidManifest.xml").readText()
        val permissions = Regex("""<uses-permission android:name="([^"]+)"""").findAll(manifest).map {
            it.groupValues[1]
        }
        assertEquals(listOf("android.permission.INTERNET"), permissions.toList())
    }
}
