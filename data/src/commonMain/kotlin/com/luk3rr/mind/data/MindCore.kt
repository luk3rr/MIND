/*
 * Filename: MindCore.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.CoreApi
import com.luk3rr.mind.core.DefaultCoreApi
import com.luk3rr.mind.core.store.KnownMigrations

/** Builds the core over the bundled SQLite and its migrations. */
object MindCore {
    internal val known =
        KnownMigrations(
            app = GeneratedMigrations.app.map { it.id },
            workspace = GeneratedMigrations.workspace.map { it.id },
            planning = GeneratedMigrations.planning.map { it.id },
            collections = GeneratedMigrations.collections.map { it.id },
            acervo = GeneratedMigrations.acervo.map { it.id },
        )

    /**
     * A core over a data folder; `nowMs` is the clock (epoch milliseconds) and `tzOffset` the time zone of the device.
     * It writes only in a folder the person marked as the app's own copy.
     */
    fun open(
        dataDir: String,
        nowMs: () -> Long,
        tzOffset: (Long) -> Int = ::systemTzOffset,
        appVersion: String = "0.0.0",
    ): CoreApi = DefaultCoreApi(
        BundledStoreFactory(nowMs = nowMs),
        dataDir,
        known,
        tzOffset,
        normalizer = platformNormalizer,
        formats = importFormats(),
        extractor = documentReader(dataDir),
        webPages = webPages(),
        opener = systemOpener(),
        pdfs = pdfDocuments(dataDir),
        bookFiles = bookFiles(dataDir),
        appVersion = appVersion,
        http = httpFetch(),
        links = linkOpener(),
        nowMs = nowMs,
    )

    /** Minutes the time zone of the device is behind UTC at an instant, like `Date.getTimezoneOffset`. */
    fun deviceTzOffset(epochMs: Long): Int = systemTzOffset(epochMs)
}
