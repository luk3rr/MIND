/*
 * Filename: PlatformNormalizer.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.workspaces.TextNormalizer

/** The Unicode forms of the platform, as `String.normalize` of JavaScript gives them. */
internal val platformNormalizer: TextNormalizer = object : TextNormalizer {
    override fun nfkc(text: String) = com.luk3rr.mind.data.nfkc(text)

    override fun nfd(text: String) = com.luk3rr.mind.data.nfd(text)
}
