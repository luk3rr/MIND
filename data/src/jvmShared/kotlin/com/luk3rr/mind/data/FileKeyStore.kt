/*
 * Filename: FileKeyStore.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.data

import com.luk3rr.mind.core.contract.KeySource
import com.luk3rr.mind.core.settings.KeyStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val KEY_ENV = "OPENROUTER_API_KEY"
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private const val KEY_BYTES = 32

/**
 * Keeps the provider key encrypted at rest with a local AES-256-GCM key, in the format earlier versions wrote
 * (`credentials.enc` is the IV, the cipher text and the tag; `keystore.key` is the 32 bytes of the key), both private
 * to the user. The environment variable wins over the stored key.
 */
internal class FileKeyStore(private val dir: File, private val env: (String) -> String?) : KeyStore {
    private val keyFile = File(dir, "keystore.key")
    private val credentialsFile = File(dir, "credentials.enc")

    private fun writePrivate(file: File, bytes: ByteArray) {
        dir.mkdirs()
        val partial = File(dir, file.name + "." + SecureRandom().nextInt(Int.MAX_VALUE) + ".tmp")
        partial.writeBytes(bytes)
        // A private file where the system can say so; Windows keeps the permissions of the folder.
        partial.setReadable(false, false)
        partial.setReadable(true, true)
        partial.setWritable(false, false)
        partial.setWritable(true, true)
        // Replaces the old file also where a plain rename refuses to (Windows).
        java.nio.file.Files.move(partial.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    private fun loadOrCreateKey(): ByteArray {
        if (keyFile.isFile) return keyFile.readBytes()
        val key = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        writePrivate(keyFile, key)
        return key
    }

    /** The stored values; a damaged or unreadable file behaves as "no key stored". */
    private fun read(): Map<String, String> {
        if (!credentialsFile.isFile) return emptyMap()
        return try {
            val data = credentialsFile.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(loadOrCreateKey(), "AES"),
                GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES),
            )
            val plain = cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES).decodeToString()
            Json.parseToJsonElement(plain).jsonObject.mapNotNull { (key, value) ->
                (value as? JsonPrimitive)?.contentOrNull?.let { key to it }
            }.toMap()
        } catch (_: java.security.GeneralSecurityException) {
            emptyMap()
        } catch (_: IllegalArgumentException) {
            emptyMap()
        }
    }

    private fun write(values: Map<String, String>) {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(loadOrCreateKey(), "AES"), GCMParameterSpec(TAG_BITS, iv))
        val text = JsonObject(values.mapValues { JsonPrimitive(it.value) }).toString()
        writePrivate(credentialsFile, iv + cipher.doFinal(text.encodeToByteArray()))
    }

    override fun apiKey(): String? = env(KEY_ENV)?.takeIf { it.isNotEmpty() } ?: read()[KEY_ENV]

    override fun source(): KeySource? = when {
        !env(KEY_ENV).isNullOrEmpty() -> KeySource.ENVIRONMENT
        read()[KEY_ENV] != null -> KeySource.STORED
        else -> null
    }

    override fun save(key: String) = write(read() + (KEY_ENV to key))

    override fun clear() {
        if (credentialsFile.isFile) write(read() - KEY_ENV)
    }
}
