/*
 * Filename: ErrorCode.kt
 * Created on: November 28, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.contract

import kotlinx.serialization.Serializable

/**
 * Stable error codes shared with the TypeScript core (`ERROR_CODES`). The names are the wire values,
 * so a code is never renamed here without changing the other side.
 */
@Serializable
enum class ErrorCode {
    VALIDATION_ERROR,
    WORKSPACE_NOT_FOUND,
    JOB_NOT_FOUND,
    JOB_NOT_ACTIVE,
    PROVIDER_KEY_MISSING,
    CONSENT_REQUIRED,
    MONTHLY_LIMIT_REACHED,
    PROVIDER_ERROR,
    UNSUPPORTED_FILE,
    EXTRACTION_FAILED,
    OCR_UNAVAILABLE,
    MATERIAL_NOT_FOUND,
    ITEM_NOT_FOUND,
    TOPIC_NOT_FOUND,
    RUN_NOT_FOUND,
    SESSION_NOT_FOUND,
    FILE_MISSING,
    PDF_PROTECTED,
    OPEN_FAILED,
    EMBEDDINGS_UNAVAILABLE,
    ARCHIVE_INCOMPATIBLE,
    ARCHIVE_INVALID,
    IMPORT_FILE_INVALID,
    IMPORT_LIMIT_EXCEEDED,
    IMPORT_EXPIRED,
    IMAGE_UNSUPPORTED,
    IMAGE_TOO_LARGE,
    IMAGE_CORRUPT,
    IMAGE_NOT_FOUND,
    INTERRUPTED,
    INTERNAL_ERROR,
}
