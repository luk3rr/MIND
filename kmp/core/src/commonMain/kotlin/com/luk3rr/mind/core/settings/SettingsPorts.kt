/*
 * Filename: settings/SettingsPorts.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.settings

import com.luk3rr.mind.core.contract.KeySource

/** Where the provider key is kept: the environment first, then an encrypted file. Only the model layer reads it. */
interface KeyStore {
    fun apiKey(): String?

    fun source(): KeySource?

    /** Stores an already trimmed key. */
    fun save(key: String)

    fun clear()

    companion object {
        /** For stores and tests that keep no key. */
        val None = object : KeyStore {
            override fun apiKey(): String? = null

            override fun source(): KeySource? = null

            override fun save(key: String) = error("no key store here")

            override fun clear() = Unit
        }
    }
}

/** What the provider answered: the status and the body as text. */
class HttpReply(val status: Int, val body: String)

/** A way to ask the provider something over the network; throws when there is no connection. */
interface HttpFetch {
    suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int): HttpReply

    /** Sends [body] (JSON text) and reads the answer. */
    suspend fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpReply =
        error("no network here")

    companion object {
        /** For stores and tests that never reach the network. */
        val None = object : HttpFetch {
            override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Int): HttpReply =
                error("no network here")
        }
    }
}
