/*
 * Filename: MindCore.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.store.KnownMigrations

/** Builds the core over the bundled SQLite and the migrations of the TypeScript core. */
object MindCore {
    private val known =
        KnownMigrations(
            app = GeneratedMigrations.app.map { it.id },
            workspace = GeneratedMigrations.workspace.map { it.id },
        )

    /** A read-only core over a data folder; `nowMs` is the clock (epoch milliseconds). */
    fun open(dataDir: String, nowMs: () -> Long): CoreApi = DefaultCoreApi(BundledStoreFactory(), dataDir, known, nowMs)
}
