/*
 * Filename: store/InkRow.kt
 * Created on: December 24, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.store

/** A mark as it is stored; [data] is the JSON of its shape. */
data class InkRow(val uid: String, val page: Int, val data: String, val createdAt: String, val deletedAt: String?)
