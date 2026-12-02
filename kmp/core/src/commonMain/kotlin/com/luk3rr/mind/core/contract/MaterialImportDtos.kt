/*
 * Filename: contract/MaterialImportDtos.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable

/** A file that was refused: its name and why. */
@Serializable
data class MaterialFileError(val file: String, val message: String)

/** `material:import` output: the materials queued (their reading goes on in the background) and the files refused. */
@Serializable
data class MaterialImportOutput(val materials: List<MaterialView>, val errors: List<MaterialFileError>)
