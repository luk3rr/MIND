/*
 * Filename: update/UpdateService.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.update

import com.luk3rr.mind.core.contract.ReleaseInfo
import com.luk3rr.mind.core.contract.UpdateCheck
import com.luk3rr.mind.core.contract.UpdateState
import com.luk3rr.mind.core.fsrs.Iso
import com.luk3rr.mind.core.settings.HttpFetch
import com.luk3rr.mind.core.store.AppStore
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject

internal const val RELEASES_API = "https://api.github.com/repos/luk3rr/MIND/releases/latest"

/** Only pages under the project's own repository are ever opened from an update notice. */
private const val RELEASES_PREFIX = "https://github.com/luk3rr/MIND/"
private const val CHECK_TIMEOUT_MS = 10_000

internal const val KEY_ENABLED = "update.enabled"
internal const val KEY_DISMISSED = "update.dismissed"

private val OK = 200..299

/** What GitHub says about the latest release. */
private class Published(val tag: String, val url: String, val unfinished: Boolean)

private fun JsonObject.text(key: String) =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw IllegalArgumentException("no $key")

private fun JsonObject.flag(key: String): Boolean {
    val value = this[key] ?: return false
    return (value as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
        ?: throw IllegalArgumentException("$key is not a boolean")
}

private fun published(body: String): Published {
    val fields = Json.parseToJsonElement(body).jsonObject
    val draft = fields.flag("draft")
    val prerelease = fields.flag("prerelease")
    return Published(fields.text("tag_name"), fields.text("html_url"), draft || prerelease)
}

/**
 * Asks GitHub for the latest release of MIND and tells whether it is newer than the installed version. It sends no
 * data about the person or the computer: one anonymous GET to the public API. What it found is kept while the app runs.
 */
internal class UpdateService(private val http: HttpFetch, private val current: String, private val nowMs: () -> Long) {
    private var latest: ReleaseInfo? = null
    private var checkedAt: String? = null

    private fun isNewer(version: String): Boolean {
        val remote = parseVersion(version) ?: return false
        val installed = parseVersion(current) ?: return false
        return remote > installed
    }

    /** The release on offer, dismissed or not; `null` when there is none. */
    fun release(): ReleaseInfo? = latest?.takeIf { isNewer(it.version) }

    suspend fun state(store: AppStore): UpdateState {
        val settings = store.settingValues()
        val shown = release()?.takeIf { settings[KEY_DISMISSED] != it.version }
        return UpdateState(settings[KEY_ENABLED] != "0", current, shown, checkedAt)
    }

    private suspend fun ask(): Published {
        val headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "MIND")
        val reply = http.get(RELEASES_API, headers, CHECK_TIMEOUT_MS)
        check(reply.status in OK) { "HTTP ${reply.status}" }
        return published(reply.body)
    }

    private fun keep(found: Published) {
        val version = parseVersion(found.tag)
        latest = version?.takeUnless { found.unfinished || !found.url.startsWith(RELEASES_PREFIX) }
            ?.let { ReleaseInfo(it.toString(), found.url) }
    }

    /**
     * Looks for a newer release. The automatic check obeys the setting; [force] (the person asked) does not. A failure
     * is never thrown: it is the outcome `error`.
     */
    suspend fun check(store: AppStore, force: Boolean): UpdateCheck {
        if (!force && !state(store).enabled) return UpdateCheck("disabled", state(store), null)
        try {
            keep(ask())
            checkedAt = Iso.format(nowMs())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            return UpdateCheck("error", state(store), null)
        }
        val found = release()
        return UpdateCheck(if (found == null) "current" else "available", state(store), found)
    }
}
