/*
 * Filename: ReaderActivity.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/** Entry of the reader proof of concept: opens the sample PDF that ships with the app. */
class ReaderActivity : ComponentActivity() {
    private var document: PdfDocument? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pdf = PdfDocument.fromAsset(this, SAMPLE_PDF).also { document = it }
        setContent { ReaderScreen(pdf) }
    }

    override fun onDestroy() {
        document?.close()
        document = null
        super.onDestroy()
    }

    companion object {
        const val SAMPLE_PDF = "sample-study.pdf"
    }
}
