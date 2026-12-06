/*
 * Filename: HelpGroup.kt
 * Created on: December 6, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.ui.controls

/** One group of a help list: a short title and the lines under it, each a key and what it does. */
class HelpGroup(val title: String, val lines: List<Pair<String, String>>)
